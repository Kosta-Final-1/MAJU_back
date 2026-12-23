package web.mvc.maju_back.notification.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import web.mvc.maju_back.notification.domain.NotificationDelivery;
import web.mvc.maju_back.notification.domain.OccasionType;

/**
 * 지금 시점에 읽은 오늘 챙길 것들과 회원별 ACTIVE 페르소나다.
 * 새 계획을 만들 때와, 저장된 계획을 보내기 직전에 "지금도 보내도 되는지" 확인할 때 같이 쓴다.
 *
 * @param datedTargets 오늘 기념일인 날짜 있는 기억 줄
 * @param undatedTargets 오늘이 기억을 남긴 날인 날짜 없는 기억 줄. 한국 날짜로 이미 걸렀다
 * @param holiday 오늘 공휴일. 없으면 빈 값이다
 * @param categories 두 종류 기억의 id별 카테고리
 * @param personasByMember 기억이 있는 회원의 회원 id별 ACTIVE 페르소나. 기기와 상관없이 읽는다. id 순서다
 * @param holidayPersonasByMember 공휴일에 기기가 있는 회원의 회원 id별 ACTIVE 페르소나. 공휴일이 아니면 비어 있다. id 순서다
 */
public record TodayOccasions(
        List<AnniversaryTarget> datedTargets,
        List<UndatedTarget> undatedTargets,
        Optional<Holiday> holiday,
        Map<Long, Set<String>> categories,
        Map<Long, List<AnniversaryPersona>> personasByMember,
        Map<Long, List<AnniversaryPersona>> holidayPersonasByMember) {

    /** 오늘 챙길 것이 하나도 없으면 true다. 그러면 새 계획을 만들지 않는다. */
    public boolean isEmpty() {
        return datedTargets.isEmpty() && undatedTargets.isEmpty() && holiday.isEmpty();
    }

    /**
     * 저장된 계획을 지금도 보내도 되면 true다. 발송 기록 키의 종류에 맞게 확인한다.
     * 안 되면 보내지 않고, 다른 기억이나 페르소나로 대체하지도 않는다.
     */
    public boolean isStillValid(NotificationDelivery delivery) {
        OccasionType type = delivery.occasionType();
        if (type == null) {
            return false;
        }
        return switch (type) {
            case MEMORY -> isMemoryStillValid(datedTargets, delivery, delivery.memoryInfoId());
            case UNDATED -> isMemoryStillValid(undatedTargets, delivery, delivery.undatedMemoryInfoId());
            case HOLIDAY -> isHolidayStillValid(delivery);
        };
    }

    /**
     * 기억이 아직 오늘 대상이고, 지금도 그 페르소나와 연결돼 있으면 true다.
     * 기억과 페르소나를 따로 보면, 기억의 연결이 젠남에서 엄마로 바뀌어도 둘 다 남아 있어 젠남이 다시 보내게 된다.
     * - 나에 대한 기억(페르소나 없는 줄이 있음)이면 회원의 ACTIVE 페르소나 누구나 보낼 수 있다.
     * - 특정 페르소나와 연결된 기억이면 지금 연결된 페르소나만 보낼 수 있다. 대상 조회가 ACTIVE 페르소나 줄만 남겨서 비활성도 걸러진다.
     */
    private boolean isMemoryStillValid(List<? extends MemoryRow> targets, NotificationDelivery delivery,
                                       Long memoryInfoId) {
        List<? extends MemoryRow> rows = targets.stream()
                .filter(target -> target.memberId().equals(delivery.getMemberId())
                        && target.memoryInfoId().equals(memoryInfoId))
                .toList();
        if (rows.isEmpty()) {
            return false;
        }
        boolean forAllPersonas = rows.stream().anyMatch(row -> row.personaId() == null);
        if (forAllPersonas) {
            return isActivePersona(delivery);
        }
        return rows.stream().anyMatch(row -> delivery.getPersonaId().equals(row.personaId()));
    }

    /**
     * 오늘이 아직 그 공휴일이고, 그 페르소나가 아직 ACTIVE이며 관계도 그날 대상에 맞으면 true다.
     * 아침에 계획한 뒤 관계에서 "가족"을 뺐다면, 오후 재시도 때 어버이날 알림을 보내지 않게 한다.
     * 공휴일 목록만 본다. 기억용 목록을 섞으면 먼저 읽은 오래된 관계로 판단할 수 있어서다.
     */
    private boolean isHolidayStillValid(NotificationDelivery delivery) {
        if (holiday.isEmpty() || !holiday.get().name().equals(delivery.occasionId())) {
            return false;
        }
        return holidayPersonasByMember.getOrDefault(delivery.getMemberId(), List.of()).stream()
                .anyMatch(persona -> persona.id().equals(delivery.getPersonaId())
                        && persona.matches(holiday.get().audience()));
    }

    private boolean isActivePersona(NotificationDelivery delivery) {
        return personasByMember.getOrDefault(delivery.getMemberId(), List.of()).stream()
                .anyMatch(persona -> persona.id().equals(delivery.getPersonaId()));
    }
}
