package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatMessageSendRequest;
import web.mvc.maju_back.chat.dto.ChatMessageSendResponse;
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
import web.mvc.maju_back.persona.domain.PersonaStatus;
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
    private final ChatReplyGenerator chatReplyGenerator = mock(ChatReplyGenerator.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final ChatMessageService service = new ChatMessageService(
            chatRoomRepository, chatMessageRepository, chatReplyGenerator, chatReadPositionRepository, entityManager,
            new ChatSelectedContentResolver(chatMessageRepository));

    /** 활성 상태의 내 방을 준비합니다. 방 번호는 1입니다. */
    private ChatRoom givenActiveRoom() {
        Persona persona = mock(Persona.class);
        when(persona.getStatus()).thenReturn(PersonaStatus.ACTIVE);

        ChatRoom room = mock(ChatRoom.class);
        when(room.getId()).thenReturn(1L);
        when(room.getStatus()).thenReturn("ACTIVE");
        when(room.getPersona()).thenReturn(persona);

        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(room));
        return room;
    }

    @Test
    void sendSavesUserAndPersonaMessagesAndMarksBothSent() {
        // 준비: 저장하면 번호가 붙은 그대로 돌려주도록 합니다.
        givenActiveRoom();
        when(chatMessageRepository.findByChatRoomIdAndSenderTypeAndClientRequestId(eq(1L), eq("USER"), eq(REQUEST_ID)))
                .thenReturn(Optional.empty());
        when(chatMessageRepository.save(any(ChatMessage.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(chatReplyGenerator.generate(any(ChatRoom.class), eq("안녕"))).thenReturn("반가워요");

        // 실행
        ChatMessageSendResponse response = service.sendMessage(
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "TEXT", "안녕"));

        // 확인: 사용자 글과 페르소나 글이 모두 성공(sent) 상태로 돌아옴
        assertEquals("USER", response.userMessage().senderType());
        assertEquals("안녕", response.userMessage().content());
        assertEquals(true, response.userMessage().sent());
        assertEquals("PERSONA", response.assistantMessage().senderType());
        assertEquals("반가워요", response.assistantMessage().content());
        assertEquals(true, response.assistantMessage().sent());
        verify(chatMessageRepository, times(2)).save(any(ChatMessage.class));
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
                7L, 1L, new ChatMessageSendRequest(REQUEST_ID, "IMAGE", "안녕")));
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
        verifyNoInteractions(chatReplyGenerator);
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
