package web.mvc.maju_back.notification.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.memory.domain.constant.MemoryCategory;
import web.mvc.maju_back.notification.repository.AnniversaryQueryRepository;

/**
 * 오늘 챙길 것(날짜 있는 기억, 날짜 없는 기억, 공휴일)과 그 회원들의 ACTIVE 페르소나를 지금 시점 기준으로 읽는다.
 * 서비스에는 발송 흐름만 남기고, 읽고 거르는 일은 여기 모은다.
 */
@Component
@RequiredArgsConstructor
public class TodayOccasionReader {

    // 사용자와 정한 규칙: 이 카테고리가 하나라도 붙은 기억은 보내지 않는다. 그 밖에는 카테고리가 없어도 보낸다.
    static final Set<String> EXCLUDED_CATEGORIES = Set.of(
            MemoryCategory.SECRET.getCategoryName(),
            MemoryCategory.REGRET.getCategoryName(),
            MemoryCategory.DARK_HISTORY.getCategoryName());

    private final AnniversaryQueryRepository queryRepository;

    /** today는 한국 날짜다. */
    public TodayOccasions read(LocalDate today) {
        List<AnniversaryTarget> dated = queryRepository.findTargets(
                today.getMonthValue(), AnniversaryDays.of(today), EXCLUDED_CATEGORIES);
        List<UndatedTarget> undated = readUndated(today);
        Optional<Holiday> holiday = Holiday.on(today);

        Map<Long, Set<String>> categories = categoriesByMemory(dated, undated);
        // 대상 조회와 카테고리 조회 사이에 기억이 "비밀" 등으로 바뀌었을 수 있어, 새로 읽은 카테고리로 한 번 더 거른다.
        List<AnniversaryTarget> allowedDated = withoutExcluded(dated, categories);
        List<UndatedTarget> allowedUndated = withoutExcluded(undated, categories);

        Map<Long, List<AnniversaryPersona>> personas = personasByMember(allowedDated, allowedUndated);
        Map<Long, List<AnniversaryPersona>> holidayPersonas = holidayPersonasByMember(holiday.isPresent());
        return new TodayOccasions(allowedDated, allowedUndated, holiday, categories, personas, holidayPersonas);
    }

    // DB에서 넉넉하게 찾은 뒤, 기억을 남긴 시각을 한국 날짜로 바꿔 오늘인 것만 남긴다(UndatedDays 설명 참고).
    private List<UndatedTarget> readUndated(LocalDate today) {
        List<UndatedTarget> candidates = queryRepository.findUndatedTargets(
                UndatedDays.candidateMonths(today),
                UndatedDays.candidateDays(today),
                UndatedDays.startOfYear(today, AnniversaryNotificationService.KOREA),
                EXCLUDED_CATEGORIES);
        return candidates.stream()
                .filter(target -> UndatedDays.isToday(target.createdAt(), today, AnniversaryNotificationService.KOREA))
                .toList();
    }

    // 두 종류 기억의 카테고리를 한 번에 가져온다. 기억마다 따로 조회하지 않게 한다.
    private Map<Long, Set<String>> categoriesByMemory(List<AnniversaryTarget> dated, List<UndatedTarget> undated) {
        Set<Long> memoryInfoIds = new HashSet<>();
        dated.forEach(target -> memoryInfoIds.add(target.memoryInfoId()));
        undated.forEach(target -> memoryInfoIds.add(target.memoryInfoId()));
        if (memoryInfoIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Set<String>> categories = new LinkedHashMap<>();
        for (Object[] row : queryRepository.findCategories(memoryInfoIds)) {
            categories.computeIfAbsent((Long) row[0], key -> new HashSet<>()).add((String) row[1]);
        }
        return categories;
    }

    private <T extends MemoryRow> List<T> withoutExcluded(List<T> targets, Map<Long, Set<String>> categories) {
        return targets.stream()
                .filter(target -> !hasExcludedCategory(categories.get(target.memoryInfoId())))
                .toList();
    }

    private boolean hasExcludedCategory(Set<String> categories) {
        return categories != null && categories.stream().anyMatch(EXCLUDED_CATEGORIES::contains);
    }

    /**
     * 기억이 있는 회원은 기기와 상관없이 ACTIVE 페르소나를 읽는다. 기기를 나중에 등록해도 재시도로 받게 하려는 기존 방식이다.
     */
    private Map<Long, List<AnniversaryPersona>> personasByMember(
            List<AnniversaryTarget> dated, List<UndatedTarget> undated) {
        Map<Long, List<AnniversaryPersona>> personas = new LinkedHashMap<>();
        Set<Long> memberIds = new LinkedHashSet<>();
        dated.forEach(target -> memberIds.add(target.memberId()));
        undated.forEach(target -> memberIds.add(target.memberId()));
        if (!memberIds.isEmpty()) {
            groupByMember(queryRepository.findActivePersonas(memberIds), personas);
        }
        return personas;
    }

    /**
     * 공휴일 알림은 기기가 있는 회원만 받는다. 기억용 목록과 따로 둔다.
     * 섞으면 기억만 있고 기기가 없는 회원에게도 공휴일 계획이 생기고, 보낼 때마다 채팅방부터 만들게 된다.
     * 공휴일이 아닌 날에는 전체 회원 조회를 하지 않는다.
     */
    private Map<Long, List<AnniversaryPersona>> holidayPersonasByMember(boolean holiday) {
        Map<Long, List<AnniversaryPersona>> personas = new LinkedHashMap<>();
        if (holiday) {
            groupByMember(queryRepository.findPushablePersonas(), personas);
        }
        return personas;
    }

    // 조회 결과가 회원·id 순서라, 순서를 지키며 회원별로 묶는다. 오후·저녁에 돌아가며 고를 때 이 순서를 쓴다.
    private void groupByMember(List<Object[]> rows, Map<Long, List<AnniversaryPersona>> personas) {
        for (Object[] row : rows) {
            personas.computeIfAbsent((Long) row[0], key -> new ArrayList<>())
                    .add(new AnniversaryPersona((Long) row[1], (String) row[2], (String) row[3], (String) row[4]));
        }
    }
}
