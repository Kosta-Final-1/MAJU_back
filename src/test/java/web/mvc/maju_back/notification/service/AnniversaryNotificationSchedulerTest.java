package web.mvc.maju_back.notification.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AnniversaryNotificationSchedulerTest {

    private final AnniversaryNotificationService service = mock(AnniversaryNotificationService.class);

    @Test
    @DisplayName("꺼져 있으면 알림을 보내지 않는다")
    void doesNothingWhenDisabled() {
        new AnniversaryNotificationScheduler(service, false).sendAnniversaryNotifications();

        verify(service, never()).sendCurrentSlot();
    }

    @Test
    @DisplayName("켜져 있으면 지금 시간대 알림을 보낸다")
    void sendsWhenEnabled() {
        new AnniversaryNotificationScheduler(service, true).sendAnniversaryNotifications();

        verify(service).sendCurrentSlot();
    }

    @Test
    @DisplayName("실행 중 오류가 나도 예외를 밖으로 던지지 않아 다음 정각에 다시 돈다")
    void swallowsFailure() {
        when(service.sendCurrentSlot()).thenThrow(new IllegalStateException("db down"));

        new AnniversaryNotificationScheduler(service, true).sendAnniversaryNotifications();

        verify(service).sendCurrentSlot();
    }
}
