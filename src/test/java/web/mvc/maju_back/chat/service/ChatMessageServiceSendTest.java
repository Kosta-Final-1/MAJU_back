package web.mvc.maju_back.chat.service;

import web.mvc.maju_back.image.repository.ImageRepository;
import jakarta.persistence.EntityManager;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatMessageSendRequest;
import web.mvc.maju_back.chat.dto.ChatMessageSendResponse;
import web.mvc.maju_back.chat.dto.ChatReplyJob;
import web.mvc.maju_back.chat.exception.ChatRoomInactiveException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.IdempotencyConflictException;
import web.mvc.maju_back.chat.exception.InvalidMessageRequestException;
import web.mvc.maju_back.chat.exception.UnsupportedMessageTypeException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ChatMessageServiceSendTest {

    private static final String REQUEST_ID = "11111111-1111-1111-1111-111111111111";

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReplyService chatReplyService = mock(ChatReplyService.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final ChatMessageService service = new ChatMessageService(
            chatRoomRepository, chatMessageRepository, chatReplyService, chatReadPositionRepository, entityManager,
            new ChatSelectedContentResolver(chatMessageRepository), transactionTemplate, mock(ImageRepository.class));

    {
        // 트랜잭션 템플릿은 받은 작업을 그대로 실행하게 합니다.
        when(transactionTemplate.execute(any())).thenAnswer(
                invocation -> invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
    }

    /** 활성 상태의 내 방을 준비합니다. 방 번호는 1입니다. */
    private ChatRoom givenActiveRoom() {
        Persona persona = mock(Persona.class);
        when(persona.getStatus()).thenReturn(PersonaStatus.ACTIVE);
        when(persona.getPersonaInfo()).thenReturn(mock(PersonaInfo.class));

        ChatRoom room = mock(ChatRoom.class);
        when(room.getId()).thenReturn(1L);
        when(room.getStatus()).thenReturn("ACTIVE");
        when(room.getPersona()).thenReturn(persona);

        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(room));
        return room;
    }

    @Test
    void sendSavesUserMessageAndFillsReplyOutsideTransaction() {
        // 준비: 저장하면 번호가 붙은 그대로 돌려주고, 답장 채우기는 성공한 답변을 돌려줍니다.
        givenActiveRoom();
        when(chatMessageRepository.findByChatRoomIdAndSenderTypeAndClientRequestId(eq(1L), eq("USER"), eq(REQUEST_ID)))
                .thenReturn(Optional.empty());
        when(chatMessageRepository.save(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        ChatLastMessageResponse filled = new ChatLastMessageResponse(
                "2", "1", "PERSONA", "TEXT", "반가워요", null, true, false, null, Instant.now());
        when(chatReplyService.reply(any(ChatReplyJob.class))).thenReturn(Optional.of(filled));

        // 실행
        ChatMessageSendResponse response = service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", "안녕"));

        // 확인: 사용자 글은 성공, 답장은 채운 결과. 저장은 사용자 글과 빈 답변 행 두 번입니다.
        assertEquals("USER", response.userMessage().senderType());
        assertEquals("안녕", response.userMessage().content());
        assertEquals(true, response.userMessage().sent());
        assertEquals(filled, response.assistantMessage());
        verify(chatMessageRepository, times(2)).save(any(ChatMessage.class));

        ArgumentCaptor<ChatReplyJob> job = ArgumentCaptor.forClass(ChatReplyJob.class);
        verify(chatReplyService).reply(job.capture());
        assertEquals(7L, job.getValue().memberId());
        assertEquals(1L, job.getValue().roomId());
        assertEquals("안녕", job.getValue().question());
    }

    @Test
    void sendReturnsPendingReplyWhenReplyFails() {
        givenActiveRoom();
        when(chatMessageRepository.findByChatRoomIdAndSenderTypeAndClientRequestId(eq(1L), eq("USER"), eq(REQUEST_ID)))
                .thenReturn(Optional.empty());
        when(chatMessageRepository.save(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(chatReplyService.reply(any(ChatReplyJob.class))).thenReturn(Optional.empty());

        ChatMessageSendResponse response = service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", "안녕"));

        // 확인: 사용자 글은 저장되어 성공, 답장은 빈 글자로 실패 상태(sent=false). DB 제약 때문에 NULL이 아니어야 합니다.
        assertEquals(true, response.userMessage().sent());
        assertEquals("PERSONA", response.assistantMessage().senderType());
        assertEquals("", response.assistantMessage().content());
        assertEquals(false, response.assistantMessage().sent());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1111", "11111111-1111-1111-1111-11111111111"})
    void invalidClientRequestIdIsRejected(String clientRequestId) {
        assertThrows(InvalidMessageRequestException.class, () -> service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(clientRequestId, "TEXT", "안녕")));
        verifyNoInteractions(chatRoomRepository, chatMessageRepository);
    }

    @Test
    void nonTextMessageTypeIsRejected() {
        assertThrows(UnsupportedMessageTypeException.class, () -> service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "VIDEO", "안녕")));
        verifyNoInteractions(chatRoomRepository, chatMessageRepository);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void blankContentIsRejected(String content) {
        assertThrows(InvalidMessageRequestException.class, () -> service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", content)));
        verifyNoInteractions(chatRoomRepository, chatMessageRepository);
    }

    @Test
    void contentOver4000CharsIsRejected() {
        String tooLong = "a".repeat(4001);

        assertThrows(InvalidMessageRequestException.class, () -> service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", tooLong)));
    }

    @Test
    void roomNotOwnedIsNotFound() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.empty());

        assertThrows(ChatRoomNotFoundException.class, () -> service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", "안녕")));
        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void inactiveRoomIsRejected() {
        ChatRoom room = givenActiveRoom();
        when(room.getStatus()).thenReturn("INACTIVE");

        assertThrows(ChatRoomInactiveException.class, () -> service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", "안녕")));
        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void sameRequestIdWithSameContentReturnsPreviousResultWithoutSavingAgain() {
        ChatRoom room = givenActiveRoom();
        ChatMessage oldUser = ChatMessage.builder().chatRoom(room).senderType("USER").messageType("TEXT")
                .content("안녕").clientRequestId(REQUEST_ID).build();
        ChatMessage oldReply = ChatMessage.builder().chatRoom(room).senderType("PERSONA").messageType("TEXT")
                .content("반가워요").clientRequestId("reply-id").build();
        when(chatMessageRepository.findByChatRoomIdAndSenderTypeAndClientRequestId(1L, "USER", REQUEST_ID))
                .thenReturn(Optional.of(oldUser));
        when(chatMessageRepository.findByChatRoomIdAndSenderTypeAndClientRequestId(eq(1L), eq("PERSONA"), anyString()))
                .thenReturn(Optional.of(oldReply));

        ChatMessageSendResponse response = service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", "안녕"));

        assertEquals("안녕", response.userMessage().content());
        assertEquals("반가워요", response.assistantMessage().content());
        verify(chatMessageRepository, never()).save(any(ChatMessage.class));
        verifyNoInteractions(chatReplyService);
    }

    @Test
    void sameRequestIdWithDifferentContentIsConflict() {
        ChatRoom room = givenActiveRoom();
        ChatMessage oldUser = ChatMessage.builder().chatRoom(room).senderType("USER").messageType("TEXT")
                .content("안녕").clientRequestId(REQUEST_ID).build();
        when(chatMessageRepository.findByChatRoomIdAndSenderTypeAndClientRequestId(1L, "USER", REQUEST_ID))
                .thenReturn(Optional.of(oldUser));

        assertThrows(IdempotencyConflictException.class, () -> service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", "다른 내용")));
    }

    @Test
    void sameRequestIdReturnsPreviousReplyWithSelectedCandidate() {
        ChatRoom room = givenActiveRoom();
        ChatMessage oldUser = ChatMessage.builder().chatRoom(room).senderType("USER").messageType("TEXT")
                .content("안녕").clientRequestId(REQUEST_ID).build();
        ChatMessage oldReply = ChatMessage.builder().chatRoom(room).senderType("PERSONA").messageType("TEXT")
                .content("반가워요").clientRequestId("reply-id").build();
        ReflectionTestUtils.setField(oldReply, "id", 2L);
        oldReply.changeFeedbackApplied(true);
        ChatSelectedContentRow row = mock(ChatSelectedContentRow.class);
        when(row.getMessageId()).thenReturn(2L);
        when(row.getCandidateId()).thenReturn(501L);
        when(row.getContent()).thenReturn("고친 답");
        when(chatMessageRepository.findByChatRoomIdAndSenderTypeAndClientRequestId(1L, "USER", REQUEST_ID))
                .thenReturn(Optional.of(oldUser));
        when(chatMessageRepository.findByChatRoomIdAndSenderTypeAndClientRequestId(eq(1L), eq("PERSONA"), anyString()))
                .thenReturn(Optional.of(oldReply));
        when(chatMessageRepository.findSelectedContents(List.of(2L))).thenReturn(List.of(row));

        ChatMessageSendResponse response = service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", "안녕"));

        assertEquals("고친 답", response.assistantMessage().content());
        assertEquals("501", response.assistantMessage().selectedCandidateId());
    }
}
