package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatMessageRetryResponse;
import web.mvc.maju_back.chat.dto.ChatReplyJob;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatReplyFailedException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.MessageNotRetryableException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatMessageRetryServiceTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReplyService chatReplyService = mock(ChatReplyService.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);

    private final ChatMessageRetryService service = new ChatMessageRetryService(
            chatRoomRepository, chatMessageRepository, chatReplyService, entityManager, transactionTemplate);

    private ChatRoom room = mock(ChatRoom.class);

    {
        // 트랜잭션 템플릿은 받은 작업을 그대로 실행하게 합니다.
        when(transactionTemplate.execute(any())).thenAnswer(
                invocation -> invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        Persona persona = mock(Persona.class);
        when(persona.getPersonaInfo()).thenReturn(mock(PersonaInfo.class));
        when(room.getPersona()).thenReturn(persona);
    }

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

    // 재처리할 수 있는 실패 답변(11)과 그 앞의 질문(10)을 준비합니다.
    private void givenRetryableReply() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L))
                .thenReturn(Optional.of(message(11L, "PERSONA", null)));
        when(chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(1L, 11L)).thenReturn(false);
        when(chatMessageRepository.findFirstByChatRoomIdAndIdLessThanAndSenderTypeOrderByIdDesc(1L, 11L, "USER"))
                .thenReturn(Optional.of(message(10L, "USER", "안녕")));
    }

    @Test
    void retryPassesQuestionToReplyServiceAndReturnsFilledReply() {
        givenRetryableReply();
        ChatLastMessageResponse filled = new ChatLastMessageResponse(
                "11", "1", "PERSONA", "TEXT", "새 답변", null, true, false, null, Instant.now());
        when(chatReplyService.reply(any(ChatReplyJob.class))).thenReturn(Optional.of(filled));

        ChatMessageRetryResponse response = service.retry(7L, 1L, 11L);

        assertEquals(filled, response.assistantMessage());
        ArgumentCaptor<ChatReplyJob> job = ArgumentCaptor.forClass(ChatReplyJob.class);
        verify(chatReplyService).reply(job.capture());
        assertEquals(10L, job.getValue().questionMessageId());
        assertEquals(11L, job.getValue().replyMessageId());
        assertEquals("안녕", job.getValue().question());
    }

    @Test
    void retryFailureIsServiceUnavailable() {
        givenRetryableReply();
        when(chatReplyService.reply(any(ChatReplyJob.class))).thenReturn(Optional.empty());

        assertThrows(ChatReplyFailedException.class, () -> service.retry(7L, 1L, 11L));
    }

    @Test
    void succeededReplyIsNotRetryable() {
        givenMyRoom();
        ChatMessage ok = message(11L, "PERSONA", "답변");
        ok.markSent();
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L)).thenReturn(Optional.of(ok));

        assertThrows(MessageNotRetryableException.class, () -> service.retry(7L, 1L, 11L));
        verifyNoInteractions(chatReplyService);
    }

    @Test
    void replyWithLaterMessageIsNotRetryable() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L))
                .thenReturn(Optional.of(message(11L, "PERSONA", "")));
        when(chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(1L, 11L)).thenReturn(true);

        assertThrows(MessageNotRetryableException.class, () -> service.retry(7L, 1L, 11L));
        verifyNoInteractions(chatReplyService);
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
