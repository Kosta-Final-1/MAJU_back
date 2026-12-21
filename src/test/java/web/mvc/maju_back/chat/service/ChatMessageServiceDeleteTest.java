package web.mvc.maju_back.chat.service;

import web.mvc.maju_back.image.repository.ImageRepository;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.Test;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.MessageDeleteNotAllowedException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatMessageServiceDeleteTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReplyService chatReplyService = mock(ChatReplyService.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final ChatMessageService service = new ChatMessageService(
            chatRoomRepository, chatMessageRepository, chatReplyService, chatReadPositionRepository, entityManager,
            new ChatSelectedContentResolver(chatMessageRepository), transactionTemplate, mock(ImageRepository.class));

    private void givenMyRoom() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(mock(ChatRoom.class)));
    }

    /** 테스트용 메시지를 만듭니다. 만들면 실패(status=false) 상태이고, sent가 true이면 성공 도장을 찍습니다. */
    private ChatMessage message(String senderType, boolean sent) {
        ChatMessage message = ChatMessage.builder()
                .chatRoom(mock(ChatRoom.class))
                .senderType(senderType)
                .messageType("TEXT")
                .content("안녕")
                .clientRequestId("req-1")
                .build();
        if (sent) {
            message.markSent();
        }
        return message;
    }

    @Test
    void failedTailMessageIsDeleted() {
        givenMyRoom();
        ChatMessage failed = message("PERSONA", false);
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L)).thenReturn(Optional.of(failed));
        when(chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(1L, 10L)).thenReturn(false);

        service.deleteMessage(7L, 1L, 10L);

        verify(chatMessageRepository).delete(failed);
    }

    @Test
    void failedUserMessageIsAlsoDeleted() {
        givenMyRoom();
        ChatMessage failed = message("USER", false);
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L)).thenReturn(Optional.of(failed));
        when(chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(1L, 10L)).thenReturn(false);

        service.deleteMessage(7L, 1L, 10L);

        verify(chatMessageRepository).delete(failed);
    }

    @Test
    void roomNotOwnedIsNotFound() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.empty());

        assertThrows(ChatRoomNotFoundException.class, () -> service.deleteMessage(7L, 1L, 10L));
        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void missingOrOtherRoomMessageIsNotFound() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L)).thenReturn(Optional.empty());

        assertThrows(ChatMessageNotFoundException.class, () -> service.deleteMessage(7L, 1L, 10L));
        verify(chatMessageRepository, never()).delete(any(ChatMessage.class));
    }

    @Test
    void sentMessageCannotBeDeleted() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.of(message("PERSONA", true)));

        assertThrows(MessageDeleteNotAllowedException.class, () -> service.deleteMessage(7L, 1L, 10L));
        verify(chatMessageRepository, never()).delete(any(ChatMessage.class));
    }

    @Test
    void messageWithLaterMessageCannotBeDeleted() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.of(message("PERSONA", false)));
        when(chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(1L, 10L)).thenReturn(true);

        assertThrows(MessageDeleteNotAllowedException.class, () -> service.deleteMessage(7L, 1L, 10L));
        verify(chatMessageRepository, never()).delete(any(ChatMessage.class));
    }
}
