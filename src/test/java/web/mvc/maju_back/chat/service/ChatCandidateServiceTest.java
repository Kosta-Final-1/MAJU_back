package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import web.mvc.maju_back.chat.ai.ChatCandidateGenerator;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatCandidateDraft;
import web.mvc.maju_back.chat.dto.ChatCandidateListResponse;
import web.mvc.maju_back.chat.dto.ChatCandidateResult;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.exception.LlmOutputInvalidException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.exception.NotLastAiMessageException;
import web.mvc.maju_back.chat.repository.ChatFeedbackCandidateRepository;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatCandidateServiceTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatFeedbackCandidateRepository candidateRepository = mock(ChatFeedbackCandidateRepository.class);
    private final ChatSelectedContentResolver resolver = mock(ChatSelectedContentResolver.class);
    private final ChatContextService chatContextService = mock(ChatContextService.class);
    private final ChatCandidateGenerator generator = mock(ChatCandidateGenerator.class);

    private final ChatCandidateService service = new ChatCandidateService(
            new ChatCandidateStore(chatRoomRepository, chatMessageRepository, candidateRepository, resolver,
                    mock(EntityManager.class)),
            chatContextService,
            generator);

    private ChatRoom room;
    private ChatMessage reply;

    @BeforeEach
    void setUp() {
        Persona persona = Persona.create(null, new PersonaInfo("코코", "지우", "친구", null, null, null));
        persona.activate();
        room = ChatRoom.builder().persona(persona).build();
        ReflectionTestUtils.setField(room, "id", 1L);
        reply = message(11L, "PERSONA", "원본 답변");

        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(room));
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L)).thenReturn(Optional.of(reply));
        when(chatMessageRepository.findFirstByChatRoomIdAndIdLessThanAndSenderTypeOrderByIdDesc(1L, 11L, "USER"))
                .thenReturn(Optional.of(message(10L, "USER", "안녕")));
        when(resolver.resolve(List.of(reply)))
                .thenReturn(List.of(new ChatContextMessage("11", "PERSONA", "원본 답변")));
        when(candidateRepository.saveAll(anyList())).thenAnswer(call -> call.getArgument(0));
    }

    /** 빈 후보, 현재 답변과 같은 후보, 중복 후보는 빼고 저장하며 원본은 바꾸지 않는다. */
    @Test
    void savesUsableCandidatesWithoutChangingOriginal() {
        givenAiReturns("새 답변", " ", "원본 답변", "새 답변");

        ChatCandidateListResponse response = service.regenerate(7L, 1L, 11L, 3);

        assertEquals("11", response.originalMessageId());
        assertEquals(1, response.candidates().size());
        assertEquals("새 답변", response.candidates().getFirst().content());
        assertEquals("원본 답변", reply.getContent());
        assertFalse(reply.isCurrent());
    }

    @Test
    void feedbackIsPassedToAi() {
        givenAiReturns("새 답변");

        ChatCandidateListResponse response = service.reviseByFeedback(7L, 1L, 11L, "더 다정하게", 1);

        assertEquals("새 답변", response.candidates().getFirst().content());
        verify(generator).generate(any(), any(), eq(1), eq("더 다정하게"));
    }

    @Test
    void replyWithLaterMessageIsRejectedBeforeCallingAi() {
        when(chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(1L, 11L)).thenReturn(true);

        assertThrows(NotLastAiMessageException.class, () -> service.regenerate(7L, 1L, 11L, 1));
        verifyNoInteractions(generator);
    }

    @Test
    void messageArrivingDuringGenerationIsNotSaved() {
        givenAiReturns("새 답변");
        when(chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(1L, 11L)).thenReturn(false, true);

        assertThrows(NotLastAiMessageException.class, () -> service.regenerate(7L, 1L, 11L, 1));
        verify(candidateRepository, never()).saveAll(any());
    }

    @Test
    void userMessageIsNotAiMessage() {
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.of(message(10L, "USER", "안녕")));

        assertThrows(NotAiMessageException.class, () -> service.regenerate(7L, 1L, 10L, 1));
    }

    @Test
    void aiFailureIsInvalidOutput() {
        when(generator.generate(any(), any(), anyInt(), any())).thenThrow(new IllegalStateException("AI 오류"));

        assertThrows(LlmOutputInvalidException.class, () -> service.regenerate(7L, 1L, 11L, 1));
        verify(candidateRepository, never()).saveAll(any());
    }

    private void givenAiReturns(String... contents) {
        List<ChatCandidateDraft> drafts = List.of(contents).stream()
                .map(content -> new ChatCandidateDraft(content, "이유"))
                .toList();
        when(generator.generate(any(), any(), anyInt(), any())).thenReturn(new ChatCandidateResult(drafts));
    }

    private ChatMessage message(long id, String senderType, String content) {
        ChatMessage message = ChatMessage.builder()
                .chatRoom(room)
                .senderType(senderType)
                .messageType("TEXT")
                .content(content)
                .clientRequestId("req-" + id)
                .build();
        message.markSent();
        ReflectionTestUtils.setField(message, "id", id);
        return message;
    }
}
