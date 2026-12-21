package web.mvc.maju_back.notification.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataAccessResourceFailureException;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;

import web.mvc.maju_back.notification.domain.PushDevice;
import web.mvc.maju_back.notification.repository.PushDeviceRepository;

class PushSenderTest {

    private static final Long MEMBER_ID = 1L;
    private static final PushMessage MESSAGE =
            new PushMessage("젠남", "메리 크리스마스!", "https://majuhada.xyz/maju");

    private final PushDeviceRepository repository = mock(PushDeviceRepository.class);
    private final FirebaseMessaging messaging = mock(FirebaseMessaging.class);

    @SuppressWarnings("unchecked")
    private final ObjectProvider<FirebaseMessaging> messagingProvider = mock(ObjectProvider.class);

    private final PushSender sender = new PushSender(repository, messagingProvider);

    // 기본은 키가 있는 환경처럼 FirebaseMessaging을 꺼내 주게 한다.
    @BeforeEach
    void setUp() {
        when(messagingProvider.getIfAvailable()).thenReturn(messaging);
    }

    // 키가 없는 환경(CI, 테스트, 키 없는 팀원 컴퓨터)에서는 기기를 찾지도 않고 0을 돌려준다.
    @Test
    void skipsSendingWhenFirebaseIsNotConfigured() throws Exception {
        when(messagingProvider.getIfAvailable()).thenReturn(null);

        int sentCount = sender.sendToMember(MEMBER_ID, MESSAGE);

        assertEquals(0, sentCount);
        verify(repository, never()).findAllByMemberId(any());
        verify(messaging, never()).send(any());
    }

    // 기기가 두 대면 두 대 모두에 보내고 보낸 수 2를 돌려준다.
    @Test
    void sendsToEveryDeviceOfMember() throws Exception {
        when(repository.findAllByMemberId(MEMBER_ID)).thenReturn(devices("token-1", "token-2"));

        int sentCount = sender.sendToMember(MEMBER_ID, MESSAGE);

        assertEquals(2, sentCount);
        verify(messaging, times(2)).send(any(Message.class));
    }

    // 링크가 없어도 알림은 그대로 보낸다(누르면 기본 화면이 열린다).
    @Test
    void sendsWithoutLink() throws Exception {
        when(repository.findAllByMemberId(MEMBER_ID)).thenReturn(devices("token-1"));

        int sentCount = sender.sendToMember(MEMBER_ID, new PushMessage("젠남", "안녕", null));

        assertEquals(1, sentCount);
    }

    // 토큰이 무효(UNREGISTERED)면 그 토큰을 지우고, 보낸 수에서 뺀다.
    @Test
    void deletesUnregisteredToken() throws Exception {
        when(repository.findAllByMemberId(MEMBER_ID)).thenReturn(devices("expired-token"));
        FirebaseMessagingException unregistered = failure(MessagingErrorCode.UNREGISTERED);
        when(messaging.send(any())).thenThrow(unregistered);

        int sentCount = sender.sendToMember(MEMBER_ID, MESSAGE);

        assertEquals(0, sentCount);
        verify(repository).deleteByToken("expired-token");
    }

    // 잠깐의 서버 오류 같은 다른 실패는 토큰을 지우지 않고, 다음 기기에는 계속 보낸다.
    @Test
    void keepsTokenAndContinuesOnOtherFailure() throws Exception {
        when(repository.findAllByMemberId(MEMBER_ID)).thenReturn(devices("token-1", "token-2"));
        FirebaseMessagingException unavailable = failure(MessagingErrorCode.UNAVAILABLE);
        when(messaging.send(any())).thenThrow(unavailable).thenReturn("message-id");

        int sentCount = sender.sendToMember(MEMBER_ID, MESSAGE);

        assertEquals(1, sentCount);
        verify(messaging, times(2)).send(any(Message.class));
        verify(repository, never()).deleteByToken(anyString());
    }

    // 만료 토큰을 지우다 DB 오류가 나도 예외를 밖으로 내지 않고, 다음 기기에는 계속 보낸다.
    @Test
    void continuesWhenExpiredTokenDeleteFails() throws Exception {
        when(repository.findAllByMemberId(MEMBER_ID)).thenReturn(devices("expired-token", "token-2"));
        FirebaseMessagingException unregistered = failure(MessagingErrorCode.UNREGISTERED);
        when(messaging.send(any())).thenThrow(unregistered).thenReturn("message-id");
        when(repository.deleteByToken("expired-token")).thenThrow(new DataAccessResourceFailureException("db down"));

        int sentCount = sender.sendToMember(MEMBER_ID, MESSAGE);

        assertEquals(1, sentCount);
        verify(messaging, times(2)).send(any(Message.class));
    }

    private List<PushDevice> devices(String... tokens) {
        return Arrays.stream(tokens)
                .map(token -> new PushDevice(MEMBER_ID, token))
                .toList();
    }

    // FirebaseMessagingException은 생성자가 공개되어 있지 않아서, 오류 코드만 돌려주는 가짜로 만든다.
    private FirebaseMessagingException failure(MessagingErrorCode errorCode) {
        FirebaseMessagingException exception = mock(FirebaseMessagingException.class);
        when(exception.getMessagingErrorCode()).thenReturn(errorCode);
        return exception;
    }
}
