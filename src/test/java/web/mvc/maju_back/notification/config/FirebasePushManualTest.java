package web.mvc.maju_back.notification.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.ObjectProvider;

import com.google.firebase.messaging.FirebaseMessaging;

import web.mvc.maju_back.notification.domain.PushDevice;
import web.mvc.maju_back.notification.repository.PushDeviceRepository;
import web.mvc.maju_back.notification.service.PushMessage;
import web.mvc.maju_back.notification.service.PushSender;

/**
 * 실제 FCM으로 알림 한 건을 보내 보는 수동 확인용 테스트다.
 * 키 파일 경로(APP_FIREBASE_CREDENTIALS_PATH)와 브라우저에서 받은 토큰(FCM_TEST_TOKEN)이 둘 다 있을 때만 돈다.
 * CI와 평소 빌드에는 두 값이 없어서 건너뛴다(실제 알림이 나가지 않는다).
 */
@EnabledIfEnvironmentVariable(named = "APP_FIREBASE_CREDENTIALS_PATH", matches = ".+")
@EnabledIfEnvironmentVariable(named = "FCM_TEST_TOKEN", matches = ".+")
class FirebasePushManualTest {

    private static final Long MEMBER_ID = 1L;

    @Test
    @SuppressWarnings("unchecked")
    void sendsRealPushToBrowser() throws Exception {
        // 운영과 같은 설정 코드로 FirebaseMessaging을 만든다.
        FirebaseMessaging messaging = new FirebaseConfig()
                .firebaseMessaging(System.getenv("APP_FIREBASE_CREDENTIALS_PATH"));
        ObjectProvider<FirebaseMessaging> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(messaging);

        // DB 없이 확인하려고, 회원의 기기 목록만 브라우저 토큰 하나로 대신한다.
        PushDeviceRepository repository = mock(PushDeviceRepository.class);
        when(repository.findAllByMemberId(MEMBER_ID))
                .thenReturn(List.of(new PushDevice(MEMBER_ID, System.getenv("FCM_TEST_TOKEN"))));

        int sentCount = new PushSender(repository, provider).sendToMember(MEMBER_ID,
                new PushMessage("젠남", "푸시 알림 테스트야. 잘 보이면 성공!", "https://majuhada.xyz"));

        assertEquals(1, sentCount);
    }
}
