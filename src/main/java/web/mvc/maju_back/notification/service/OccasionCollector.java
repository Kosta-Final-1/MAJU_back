package web.mvc.maju_back.notification.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * 오늘 읽은 날짜 있는 기억, 공휴일, 날짜 없는 기억을 회원별 "오늘 챙길 일" 목록으로 줄 세운다.
 * 순서는 날짜 있는 기억 → 공휴일 → 날짜 없는 기억이다(사용자와 정한 순서).
 * 사용자가 직접 날짜를 넣은 날이 가장 중요하고, 날짜 없는 기억은 "기억을 남긴 날"이라 의미가 가장 약하다.
 * DB나 FCM 없이 계산만 해서, 규칙을 테스트로 바로 확인할 수 있다.
 */
@Component
@RequiredArgsConstructor
public class OccasionCollector {

    // 시간대가 하루 세 번이라, 같은 날 챙길 일은 세 개까지만 보낸다. 나머지는 그날 알림 없이 넘어간다.
    static final int MAX_OCCASIONS_PER_DAY = 3;

    private final AnniversaryMessages anniversaryMessages;
    private final HolidayMessages holidayMessages;

    /**
     * @param datedTargets 오늘 기념일인 날짜 있는 기억 줄. 회원·기억 순서로 정렬돼 있다
     * @param categoriesByMemory 날짜 있는 기억 id별 카테고리(한글 이름)
     * @param undatedTargets 오늘이 기억을 남긴 날인 날짜 없는 기억 줄. 한국 날짜로 이미 거른 것이다
     * @param holiday 오늘 공휴일. 없으면 빈 값이다
     * @param personasByMember 회원 id별 ACTIVE 페르소나. id 순서로 정렬돼 있다
     * @return 회원 id 순서로, 회원마다 보낼 사람이 있는 일만 최대 세 개
     */
    public Map<Long, List<Occasion>> collect(
            List<AnniversaryTarget> datedTargets,
            Map<Long, Set<String>> categoriesByMemory,
            List<UndatedTarget> undatedTargets,
            Optional<Holiday> holiday,
            Map<Long, List<AnniversaryPersona>> personasByMember) {
        Map<Long, Map<Long, List<Long>>> dated =
                personaIdsByMemberAndMemory(datedTargets, AnniversaryTarget::memberId,
                        AnniversaryTarget::memoryInfoId, AnniversaryTarget::personaId);
        Map<Long, Map<Long, List<Long>>> undated =
                personaIdsByMemberAndMemory(undatedTargets, UndatedTarget::memberId,
                        UndatedTarget::memoryInfoId, UndatedTarget::personaId);

        Set<Long> memberIds = new TreeSet<>(dated.keySet());
        memberIds.addAll(undated.keySet());
        if (holiday.isPresent()) {
            memberIds.addAll(personasByMember.keySet());
        }

        Map<Long, List<Occasion>> occasionsByMember = new TreeMap<>();
        for (Long memberId : memberIds) {
            List<AnniversaryPersona> personas = personasByMember.getOrDefault(memberId, List.of());
            List<Occasion> occasions = new ArrayList<>();
            dated.getOrDefault(memberId, Map.of()).forEach((memoryInfoId, personaIds) ->
                    occasions.add(datedOccasion(memoryInfoId, personaIds, personas, categoriesByMemory)));
            holiday.ifPresent(day -> occasions.add(holidayOccasion(day, personas)));
            undated.getOrDefault(memberId, Map.of()).forEach((memoryInfoId, personaIds) ->
                    occasions.add(undatedOccasion(memoryInfoId, personaIds, personas)));

            // 보낼 사람이 없는 일(예: 가족 페르소나가 없는 회원의 어버이날)은 자리를 차지하지 않게 먼저 뺀다.
            List<Occasion> sendable = occasions.stream()
                    .filter(occasion -> !occasion.candidates().isEmpty())
                    .limit(MAX_OCCASIONS_PER_DAY)
                    .toList();
            if (!sendable.isEmpty()) {
                occasionsByMember.put(memberId, sendable);
            }
        }
        return occasionsByMember;
    }

    private Occasion datedOccasion(Long memoryInfoId, List<Long> personaIds, List<AnniversaryPersona> personas,
                                   Map<Long, Set<String>> categoriesByMemory) {
        Set<String> categories = categoriesByMemory.getOrDefault(memoryInfoId, Set.of());
        return Occasion.memory(memoryInfoId, candidates(personaIds, personas),
                (slot, tone) -> anniversaryMessages.content(categories, slot, tone));
    }

    private Occasion undatedOccasion(Long memoryInfoId, List<Long> personaIds, List<AnniversaryPersona> personas) {
        return Occasion.undated(memoryInfoId, candidates(personaIds, personas), anniversaryMessages::undatedContent);
    }

    // 공휴일은 기억과 상관없이, 관계가 그날 대상에 맞는 페르소나가 보낸다. 예: 어버이날은 가족만
    private Occasion holidayOccasion(Holiday holiday, List<AnniversaryPersona> personas) {
        List<AnniversaryPersona> candidates = personas.stream()
                .filter(persona -> persona.matches(holiday.audience()))
                .toList();
        return Occasion.holiday(holiday, candidates,
                (slot, tone) -> holidayMessages.content(holiday, slot, tone));
    }

    /**
     * 기억을 챙길 페르소나다. 페르소나 없는 줄(나에 대한 기억)이 있으면 회원의 ACTIVE 페르소나 모두,
     * 아니면 줄에 있는 페르소나만이다. 날짜 있는 기억과 날짜 없는 기억이 같은 규칙을 쓴다.
     */
    private List<AnniversaryPersona> candidates(List<Long> personaIds, List<AnniversaryPersona> personas) {
        if (personaIds.contains(null)) {
            return personas;
        }
        return personas.stream()
                .filter(persona -> personaIds.contains(persona.id()))
                .toList();
    }

    // 회원별, 그 안에서 기억별로 연결된 페르소나 id를 모은다. 기억 하나가 페르소나마다 한 줄씩 있을 수 있어서다. 들어온 순서를 지킨다.
    private <T> Map<Long, Map<Long, List<Long>>> personaIdsByMemberAndMemory(
            List<T> rows, Function<T, Long> memberId, Function<T, Long> memoryInfoId, Function<T, Long> personaId) {
        Map<Long, Map<Long, List<Long>>> grouped = new LinkedHashMap<>();
        for (T row : rows) {
            grouped.computeIfAbsent(memberId.apply(row), key -> new LinkedHashMap<>())
                    .computeIfAbsent(memoryInfoId.apply(row), key -> new ArrayList<>())
                    .add(personaId.apply(row));
        }
        return grouped;
    }
}
