package web.mvc.maju_back.notification.service;

import java.util.List;

import web.mvc.maju_back.notification.domain.NotificationDelivery;
import web.mvc.maju_back.notification.domain.OccasionType;

/**
 * 오늘 한 회원이 챙길 일 하나다. 날짜 있는 기억, 공휴일, 날짜 없는 기억을 같은 모양으로 바꿔서
 * 계획(AnniversaryPlanner)이 종류를 몰라도 같은 규칙으로 정할 수 있게 한다.
 *
 * @param type 종류. 발송 기록 키의 앞부분이 된다
 * @param memoryInfoId 기억으로 챙기는 일이면 기억 id, 공휴일이면 null
 * @param holiday 공휴일이면 그날, 기억이면 null
 * @param candidates 이 일을 보낼 수 있는 페르소나. id 순서다
 * @param text 시간대와 보내는 페르소나 말투로 본문을 만드는 방법. 종류마다 문구를 고르는 방식이 달라서 함께 들고 다닌다
 */
public record Occasion(
        OccasionType type,
        Long memoryInfoId,
        Holiday holiday,
        List<AnniversaryPersona> candidates,
        OccasionText text
) {

    /** 시간대와 말투로 알림 본문을 만든다. */
    @FunctionalInterface
    public interface OccasionText {
        String content(NotificationSlot slot, SpeechTone tone);
    }

    public static Occasion memory(Long memoryInfoId, List<AnniversaryPersona> candidates, OccasionText text) {
        return new Occasion(OccasionType.MEMORY, memoryInfoId, null, candidates, text);
    }

    public static Occasion undated(Long memoryInfoId, List<AnniversaryPersona> candidates, OccasionText text) {
        return new Occasion(OccasionType.UNDATED, memoryInfoId, null, candidates, text);
    }

    public static Occasion holiday(Holiday holiday, List<AnniversaryPersona> candidates, OccasionText text) {
        return new Occasion(OccasionType.HOLIDAY, null, holiday, candidates, text);
    }

    /** 이 일로 이 시간대에 보내는 알림의 발송 기록 키다. 예: HOLIDAY:CHRISTMAS:MORNING */
    public String key(NotificationSlot slot) {
        return switch (type) {
            case MEMORY -> NotificationDelivery.memoryKey(memoryInfoId, slot.name());
            case UNDATED -> NotificationDelivery.undatedKey(memoryInfoId, slot.name());
            case HOLIDAY -> NotificationDelivery.holidayKey(holiday.name(), slot.name());
        };
    }
}
