package web.mvc.maju_back.notification.domain;

import java.util.Arrays;

/**
 * 자동 알림을 보낸 이유의 종류다. 발송 기록 키의 맨 앞부분이 된다. 예: HOLIDAY:CHRISTMAS:MORNING
 * 키는 DB에 저장되므로 값 이름(앞부분)은 한 번 정하면 바꾸지 않는다.
 */
public enum OccasionType {
    // 날짜를 넣은 기억의 기념일이다. 키 가운데는 기억 id다. 예: MEMORY:12:MORNING
    MEMORY,
    // 날짜 없는 기억을 남긴 날이다. 키 가운데는 기억 id다. 예: UNDATED:7:EVENING
    UNDATED,
    // 매년 같은 날짜의 공휴일이다. 키 가운데는 공휴일 이름이다. 예: HOLIDAY:CHRISTMAS:AFTERNOON
    HOLIDAY;

    // 키 조각을 잇는 글자다. 가운데 값(기억 id, 공휴일 이름)에는 이 글자가 들어가지 않는다.
    static final String SEPARATOR = ":";

    /** 종류, 가운데 값, 시간대를 이어 발송 기록 키를 만든다. */
    String key(String occasionId, String slotName) {
        return name() + SEPARATOR + occasionId + SEPARATOR + slotName;
    }

    /** 키의 맨 앞부분으로 종류를 찾는다. 모르는 앞부분이면 null이다. */
    static OccasionType fromKey(String occasionKey) {
        String prefix = occasionKey.substring(0, Math.max(occasionKey.indexOf(SEPARATOR), 0));
        return Arrays.stream(values())
                .filter(type -> type.name().equals(prefix))
                .findFirst()
                .orElse(null);
    }
}
