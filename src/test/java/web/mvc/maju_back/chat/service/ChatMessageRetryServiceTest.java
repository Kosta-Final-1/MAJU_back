package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatMessageRetryResponse;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.MessageNotRetryableException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatMessageRetryServiceTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReplyGenerator chatReplyGenerator = mock(ChatReplyGenerator.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final ChatMessageRetryService service =
            new ChatMessageRetryService(chatRoomRepository, chatMessageRepository, chatReplyGenerator, entityManager);

    private ChatRoom room = mock(ChatRoom.class);

    private ChatMessage message(long id, String senderType, String content) {
        ChatRoom chatRoom = ChatRoom.builder().build();
        ReflectionTestUtils.setField(chatRoom, "id", 1L);
        ChatMessage message = ChatMessage.builder()
                .chatRoom(chatRoom)
                .senderType(senderType)
                .messageType("TEXT")
                .content(content)
                .clientRequestId("req-" + id)
                .build();
        ReflectionTestUtils.setField(message, "id", id);
        return message;
    }

    private void givenMyRoom() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(room));
    }

    @Test
    void retryFillsSameRowAndMarksSuccess() {
        givenMyRoom();
        ChatMessage failed = message(11L, "PERSONA", "");
        ChatMessage question = message(10L, "USER", "안녕");
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L)).thenReturn(Optional.of(failed));
        when(chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(1L, 11L)).thenReturn(false);
        when(chatMessageRepository.findFirstByChatRoomIdAndIdLessThanAndSenderTypeOrderByIdDesc(1L, 11L, "USER"))
                .thenReturn(Optional.of(question));
        when(chatReplyGenerator.generate(room, "안녕")).thenReturn("새 답변");

        ChatMessageRetryResponse response = service.retry(7L, 1L, 11L);

        assertEquals("새 답변", failed.getContent());
        assertEquals(true, failed.isStatus());
        assertEquals("11", response.assistantMessage().messageId());
    }

    @Test
    void succeededReplyIsNotRetryable() {
        givenMyRoom();
        ChatMessage ok = message(11L, "PERSONA", "답변");
        ok.markSent();
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L)).thenReturn(Optional.of(ok));

        assertThrows(MessageNotRetryableException.class, () -> service.retry(7L, 1L, 11L));
        verify(chatReplyGenerator, never()).generate(any(), any());
    }

    @Test
    void replyWithLaterMessageIsNotRetryable() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L))
                .thenReturn(Optional.of(message(11L, "PERSONA", "")));
        when(chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(1L, 11L)).thenReturn(true);

        assertThrows(MessageNotRetryableException.class, () -> service.retry(7L, 1L, 11L));
        verify(chatReplyGenerator, never()).generate(any(), any());
    }

    @Test
    void userMessageIsNotAiMessage() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.of(message(10L, "USER", "안녕")));

        assertThrows(NotAiMessageException.class, () -> service.retry(7L, 1L, 10L));
    }

    @Test
    void messageNotFoundIsNotFound() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L)).thenReturn(Optional.empty());

        assertThrows(ChatMessageNotFoundException.class, () -> service.retry(7L, 1L, 11L));
    }

    @Test
    void roomNotOwnedIsNotFound() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.empty());

        assertThrows(ChatRoomNotFoundException.class, () -> service.retry(7L, 1L, 11L));
    }
}
