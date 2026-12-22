package web.mvc.maju_back.notification.service;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.WebpushConfig;
import com.google.firebase.messaging.WebpushFcmOptions;
import com.google.firebase.messaging.WebpushNotification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import web.mvc.maju_back.notification.domain.PushDevice;
import web.mvc.maju_back.notification.repository.PushDeviceRepository;

/** 회원이 등록한 모든 기기로 푸시 알림을 보내고, 더 이상 쓸 수 없는 토큰은 정리한다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PushSender {

    private final PushDeviceRepository pushDeviceRepository;
    // 키가 없는 환경(CI, 테스트, 키 없는 팀원 컴퓨터)에는 FirebaseMessaging Bean이 없어서, 있을 때만 꺼내 쓴다.
    private final ObjectProvider<FirebaseMessaging> firebaseMessaging;

    /**
     * 회원의 기기마다 알림을 보내고, 실제로 보낸 기기 수를 돌려준다.
     * 외부 호출이 오래 걸릴 수 있어 DB 트랜잭션 밖에서 부른다.
     */
    public int sendToMember(Long memberId, PushMessage message) {
        FirebaseMessaging messaging = firebaseMessaging.getIfAvailable();

        // 키가 없는 환경에서는 오류로 멈추지 않고 보내지 않은 것으로 끝낸다.
        if (messaging == null) {
            log.info("Firebase 설정이 없어 푸시를 보내지 않음 memberId={}", memberId);
            return 0;
        }

        // 기기 한 대가 실패해도 나머지 기기에는 보내도록 한 대씩 따로 보낸다.
        int sentCount = 0;
        for (PushDevice device : pushDeviceRepository.findAllByMemberId(memberId)) {
            if (sendToDevice(messaging, device, message)) {
                sentCount++;
            }
        }
        return sentCount;
    }

    private boolean sendToDevice(FirebaseMessaging messaging, PushDevice device, PushMessage message) {
        try {
            messaging.send(toFcmMessage(device.getToken(), message));
            return true;
        } catch (FirebaseMessagingException exception) {
            // 앱 삭제나 알림 끄기로 토큰이 무효가 되면, 다음부터 보내지 않게 지운다.
            if (exception.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED) {
                removeExpiredToken(device);
                return false;
            }

            // 그 밖의 실패는 알림 때문에 다른 기능이 깨지지 않게 로그만 남긴다. 토큰은 비밀에 가까워 기기 번호만 남긴다.
            log.warn("푸시 발송 실패 deviceId={} code={}", device.getId(), exception.getMessagingErrorCode());
            return false;
        }
    }

    private void removeExpiredToken(PushDevice device) {
        try {
            pushDeviceRepository.deleteByToken(device.getToken());
        } catch (DataAccessException exception) {
            // 지우다 DB 오류가 나도 다른 기기 발송은 계속한다. 토큰은 남아 있으니 다음 발송 때 다시 지운다.
            log.warn("만료 토큰 삭제 실패 deviceId={}", device.getId(), exception);
        }
    }

    private Message toFcmMessage(String token, PushMessage message) {
        // 웹 브라우저용 알림이라 제목·본문을 웹 푸시 설정(WebpushNotification)에 넣는다.
        WebpushConfig.Builder webpush = WebpushConfig.builder()
                .setNotification(new WebpushNotification(message.title(), message.body()));

        // 링크가 있을 때만 "누르면 이 화면 열기"를 붙인다.
        if (message.link() != null) {
            webpush.setFcmOptions(WebpushFcmOptions.withLink(message.link()));
        }

        return Message.builder()
                .setToken(token)
                .setWebpushConfig(webpush.build())
                .build();
    }
}
