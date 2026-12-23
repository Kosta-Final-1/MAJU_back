package web.mvc.maju_back.notification.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.notification.domain.NotificationDelivery;

/**
 * 오늘 기념일 목록으로 "이 시간대에 누가 어떤 기억으로 보낼지"를 정한다.
 * DB나 FCM 없이 계산만 해서, 규칙을 테스트로 바로 확인할 수 있다.
 */
@Component
@RequiredArgsConstructor
public class AnniversaryPlanner {

    // 시간대가 하루 세 번이라, 같은 날 기념일은 세 개까지만 보낸다. 나머지는 그날 알림 없이 넘어간다.
    private static final int MAX_MEMORIES_PER_DAY = 3;

    private final AnniversaryMessages messages;

    /**
     * @param targets 오늘 기념일 줄 목록. 회원·기억 순서로 정렬돼 있다
     * @param categoriesByMemory 기억 id별 카테고리(한글 이름)
     * @param personasByMember 회원 id별 ACTIVE 페르소나. id 순서로 정렬돼 있다
     */
    public List<PlannedNotification> plan(
            LocalDate today,
            NotificationSlot slot,
            List<AnniversaryTarget> targets,
            Map<Long, Set<String>> categoriesByMemory,
            Map<Long, List<AnniversaryPersona>> personasByMember) {
        List<PlannedNotification> planned = new ArrayList<>();
        groupByMemberAndMemory(targets).forEach((memberId, memories) -> {
            List<AnniversaryPersona> activePersonas = personasByMember.getOrDefault(memberId, List.of());
            List<List<AnniversaryTarget>> todayMemories =
                    memories.values().stream().limit(MAX_MEMORIES_PER_DAY).toList();
            // 같은 날 기념일이 여러 개면 시간대마다 하나씩 나눠 보낸다. 두 개면 아침 A, 오후 B, 저녁 A
            List<AnniversaryTarget> rows = todayMemories.get(slot.ordinal() % todayMemories.size());
            Long memoryInfoId = rows.getFirst().memoryInfoId();
            Set<String> categories = categoriesByMemory.getOrDefault(memoryInfoId, Set.of());
            for (AnniversaryPersona persona : senders(today, slot, rows, activePersonas)) {
                planned.add(new PlannedNotification(
                        memberId,
                        memoryInfoId,
                        persona.id(),
                        NotificationDelivery.memoryKey(memoryInfoId, slot.name()),
                        today,
                        persona.name(),
                        messages.content(categories, slot, persona.tone())));
            }
        });
        return planned;
    }

    // 회원별, 그 안에서 기억별로 줄을 묶는다. 기억 하나가 페르소나마다 한 줄씩 있을 수 있어서다. 들어온 순서를 지킨다.
    private Map<Long, Map<Long, List<AnniversaryTarget>>> groupByMemberAndMemory(List<AnniversaryTarget> targets) {
        Map<Long, Map<Long, List<AnniversaryTarget>>> grouped = new LinkedHashMap<>();
        for (AnniversaryTarget target : targets) {
            grouped.computeIfAbsent(target.memberId(), key -> new LinkedHashMap<>())
                    .computeIfAbsent(target.memoryInfoId(), key -> new ArrayList<>())
                    .add(target);
        }
        return grouped;
    }

    /**
     * 이 기억을 챙길 페르소나 중 이번 시간대에 보낼 사람을 고른다.
     * 아침에는 모두 보내고, 오후·저녁에는 한 명씩만 보낸다. 연도 기준으로 돌아가서 매년 보내는 사람이 바뀐다.
     */
    private List<AnniversaryPersona> senders(
            LocalDate today, NotificationSlot slot, List<AnniversaryTarget> rows,
            List<AnniversaryPersona> activePersonas) {
        List<AnniversaryPersona> candidates = candidates(rows, activePersonas);
        if (candidates.isEmpty() || slot == NotificationSlot.MORNING) {
            return candidates;
        }
        // 같은 기념일은 매년 월·일이 같아서, 날짜 순서(getDayOfYear)로 고르면 해마다 같은 사람이 된다. 그래서 연도로 돌린다.
        // 오후와 저녁이 같은 사람이 되지 않게 저녁은 한 칸 뒤 사람으로 고른다(두 명 이상일 때).
        int offset = slot == NotificationSlot.EVENING ? 1 : 0;
        int index = Math.floorMod(today.getYear() + offset, candidates.size());
        return List.of(candidates.get(index));
    }

    // 페르소나 없는 줄(나의 날)이 있으면 회원의 ACTIVE 페르소나 모두가 챙긴다. 아니면 줄에 있는 페르소나만 챙긴다.
    private List<AnniversaryPersona> candidates(List<AnniversaryTarget> rows, List<AnniversaryPersona> activePersonas) {
        boolean forAll = rows.stream().anyMatch(row -> row.personaId() == null);
        if (forAll) {
            return activePersonas;
        }
        Collection<Long> rowPersonaIds = rows.stream().map(AnniversaryTarget::personaId).toList();
        return activePersonas.stream()
                .filter(persona -> rowPersonaIds.contains(persona.id()))
                .toList();
    }
}
