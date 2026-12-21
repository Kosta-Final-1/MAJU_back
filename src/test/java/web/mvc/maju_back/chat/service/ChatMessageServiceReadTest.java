package web.mvc.maju_back.chat.service;

import web.mvc.maju_back.image.repository.ImageRepository;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import web.mvc.maju_back.chat.domain.ChatReadPosition;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatReadRequest;
import web.mvc.maju_back.chat.dto.ChatReadResponse;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.InvalidReadPositionException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import java.util.List;

import web.mvc.maju_back.chat.domain.ChatMessage;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ChatMessageServiceReadTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReplyService chatReplyService = mock(ChatReplyService.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final ChatMessageService service = new ChatMessageService(
            chatRoomRepository, chatMessageRepository, chatReplyService, chatReadPositionRepository, entityManager,
            new ChatSelectedContentResolver(chatMessageRepository), transactionTemplate, mock(ImageRepository.class));

    /** 테스트용 메시지를 만듭니다. id와 status는 DB가 정하는 값이라 직접 넣습니다. */
    private ChatMessage message(long id, boolean sent) {
        ChatMessage message = ChatMessage.builder()
                .senderType("PERSONA")
                .messageType("TEXT")
                .content("안녕")
                .clientRequestId("req-" + id)
                .build();
        ReflectionTestUtils.setField(message, "id", id);
        if (sent) {
            message.markSent();
        }
        return message;
    }

    @Test
    void firstReadSavesPositionAndReturnsUnreadCount() {
        // 준비: 내 방이 있고, 10번 메시지는 이 방의 전송 완료 메시지, 기존 읽음 위치는 없음
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(mock(ChatRoom.class)));
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.of(message(10L, true)));
        when(chatReadPositionRepository.findAllByIdChatRoomId(1L)).thenReturn(List.of());
        when(chatMessageRepository.countByChatRoomIdAndSenderTypeAndStatusTrueAndIdGreaterThan(1L, "PERSONA", 10L))
                .thenReturn(3L);

        // 실행
        ChatReadResponse response = service.markRead(7L, 1L, new ChatReadRequest("10"));

        // 확인
        assertEquals("1", response.chatRoomId());
        assertEquals("10", response.lastReadMessageId());
        assertEquals(3L, response.unreadCount());
        verify(chatReadPositionRepository).deleteByIdChatRoomId(1L);
        verify(chatReadPositionRepository).save(any(ChatReadPosition.class));
    }
    @Test
    void olderReadRequestKeepsCurrentPosition() {
        // 준비: 이미 20번까지 읽은 기록이 있고, 이번에는 10번을 읽었다고 요청함
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(mock(ChatRoom.class)));
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.of(message(10L, true)));
        when(chatReadPositionRepository.findAllByIdChatRoomId(1L))
                .thenReturn(List.of(new ChatReadPosition(1L, 20L)));
        when(chatMessageRepository.countByChatRoomIdAndSenderTypeAndStatusTrueAndIdGreaterThan(1L, "PERSONA", 20L))
                .thenReturn(0L);

        // 실행
        ChatReadResponse response = service.markRead(7L, 1L, new ChatReadRequest("10"));

        // 확인: 응답 위치는 그대로 20, 지우기·저장은 한 번도 부르지 않음
        assertEquals("20", response.lastReadMessageId());
        verify(chatReadPositionRepository, never()).deleteByIdChatRoomId(1L);
        verify(chatReadPositionRepository, never()).save(any(ChatReadPosition.class));

    }
    @Test
    void messageOfAnotherRoomIsRejected() {
        // 준비: 내 방은 있지만, 10번 메시지는 이 방에서 찾을 수 없음 (다른 방 메시지거나 없는 번호)
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(mock(ChatRoom.class)));
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.empty());

        // 실행 + 확인: 예외가 던져지고, 아무것도 저장하지 않음
        assertThrows(InvalidReadPositionException.class, () -> service.markRead(7L, 1L, new ChatReadRequest("10")));
        verify(chatReadPositionRepository, never()).save(any(ChatReadPosition.class));
    }

    @Test
    void unsentMessageIsRejected() {
        // 준비: 10번 메시지는 이 방에 있지만 아직 전송이 끝나지 않음 (status=false)
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(mock(ChatRoom.class)));
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.of(message(10L, false)));

        // 실행 + 확인
        assertThrows(InvalidReadPositionException.class, () -> service.markRead(7L, 1L, new ChatReadRequest("10")));
        verify(chatReadPositionRepository, never()).save(any(ChatReadPosition.class));
    }
    @ParameterizedTest
    @ValueSource(strings = {"abc", "0", "-5"})
    void invalidReadPositionValueIsRejected(String value) {
        assertThrows(InvalidReadPositionException.class,
                () -> service.markRead(7L, 1L, new ChatReadRequest(value)));
        verifyNoInteractions(chatReadPositionRepository);
    }

    @Test
    void nullRequestIsRejected() {
        assertThrows(InvalidReadPositionException.class, () -> service.markRead(7L, 1L, null));
    }
    @Test
    void roomNotOwnedIsNotFound() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.empty());

        assertThrows(ChatRoomNotFoundException.class, () -> service.markRead(7L, 1L, new ChatReadRequest("10")));
        verifyNoInteractions(chatReadPositionRepository);
    }

}
