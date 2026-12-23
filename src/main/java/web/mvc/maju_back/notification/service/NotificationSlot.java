package web.mvc.maju_back.notification.service;

/**
 * 기념일 알림을 보내는 하루 세 번의 시간대다. 시간대마다 다른 문구로 보낸다.
 * 실제 보내는 시각(9시·14시·20시)은 스케줄러 설정값으로 정해서, 코드를 고치지 않고 바꿀 수 있다.
 */
public enum NotificationSlot {
    MORNING,
    AFTERNOON,
    EVENING
}
