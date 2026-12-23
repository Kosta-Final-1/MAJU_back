package web.mvc.maju_back.notification.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 기념일 알림을 9시부터 21시까지 매시 정각(한국 시각)에 보낸다.
 * 시간대마다 한 번만 가고(발송 기록으로 건너뜀), 실패한 건은 같은 시간대의 다음 정각에 다시 보낸다.
 * 기본은 꺼져 있다. 운영에서 APP_NOTIFICATION_ANNIVERSARY_ENABLED=true로 켜고, 문제가 생기면 false로 바꿔 재시작하면 멈춘다.
 */
@Slf4j
@Component
@EnableScheduling
public class AnniversaryNotificationScheduler {

    private final AnniversaryNotificationService notificationService;
    private final boolean enabled;

    public AnniversaryNotificationScheduler(
            AnniversaryNotificationService notificationService,
            @Value("${app.notification.anniversary.enabled:false}") boolean enabled) {
        this.notificationService = notificationService;
        this.enabled = enabled;
    }

    @Scheduled(cron = "${app.notification.anniversary.cron:0 0 9-21 * * *}", zone = "Asia/Seoul")
    public void sendAnniversaryNotifications() {
        if (!enabled) {
            return;
        }
        try {
            notificationService.sendCurrentSlot();
        } catch (RuntimeException exception) {
            // 조회 자체가 실패해도 스케줄러는 계속 돌아야 해서 로그만 남긴다. 다음 정각에 다시 시도한다.
            log.warn("기념일 알림 실행 실패 error={}", exception.getClass().getSimpleName(), exception);
        }
    }
}
