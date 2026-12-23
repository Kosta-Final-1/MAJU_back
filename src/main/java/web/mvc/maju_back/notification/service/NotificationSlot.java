package web.mvc.maju_back.notification.service;

/**
 * 기념일 알림을 보내는 하루 세 번의 시간대다. 시간대마다 다른 문구로 보낸다.
 * 스케줄러는 매시 정각에 돌고, 지금 시각이 어느 시간대인지는 설정값(오후·저녁 시작 시각)으로 정한다.
 */
public enum NotificationSlot {
    MORNING,
    AFTERNOON,
    EVENING;

    /** 한국 시각의 "시"로 시간대를 고른다. 예: 오후 시작 14, 저녁 시작 20이면 9~13시 아침, 14~19시 오후, 20시부터 저녁이다. */
    public static NotificationSlot at(int hour, int afternoonStartHour, int eveningStartHour) {
        if (hour >= eveningStartHour) {
            return EVENING;
        }
        if (hour >= afternoonStartHour) {
            return AFTERNOON;
        }
        return MORNING;
    }
}
