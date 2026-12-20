package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import web.mvc.maju_back.chat.domain.ChatFeedbackCandidate;
import web.mvc.maju_back.chat.domain.ChatFeedbackSelection;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatSelectionResponse;
import web.mvc.maju_back.chat.exception.CandidateMismatchException;
import web.mvc.maju_back.chat.repository.ChatFeedbackCandidateRepository;
import web.mvc.maju_back.chat.repository.ChatFeedbackSelectionRepository;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatSelectionServiceTest {

    private final ChatRoomRepository rooms = mock(ChatRoomRepository.class);
    private final ChatMessageRepository messages = mock(ChatMessageRepository.class);
    private final ChatFeedbackCandidateRepository candidates = mock(ChatFeedbackCandidateRepository.class);
    private final ChatFeedbackSelectionRepository selections = mock(ChatFeedbackSelectionRepository.class);
    private final ChatEmbbedInvalidator invalidator = mock(ChatEmbbedInvalidator.class);
    private final ChatSelectionService service = new ChatSelectionService(
            rooms, messages, candidates, selections, invalidator, mock(EntityManager.class));

    private final ChatMessage reply = ChatMessage.builder().senderType("PERSONA").content("원본 답변").build();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(reply, "id", 11L);
        Persona persona = mock(Persona.class);
        when(persona.getStatus()).thenReturn(PersonaStatus.ACTIVE);
        ChatRoom room = ChatRoom.builder().persona(persona).build();
        ReflectionTestUtils.setField(room, "id", 1L);
        when(rooms.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(room));
        when(messages.findByIdAndChatRoomId(11L, 1L)).thenReturn(Optional.of(reply));
    }

    @Test
    void selectingCandidateKeepsOriginalContent() {
        ChatFeedbackCandidate candidate = ChatFeedbackCandidate.builder()
                .originalMessage(reply).content("후보 답변").reason("이유").build();
        ReflectionTestUtils.setField(candidate, "id", 501L);
        when(candidates.findByIdAndOriginalMessageId(501L, 11L)).thenReturn(Optional.of(candidate));

        ChatSelectionResponse response = service.select(7L, 1L, 11L, 501L, "더 좋아요");

        assertEquals(new ChatSelectionResponse("11", "501", "후보 답변", true), response);
        assertTrue(reply.isCurrent());
        assertEquals("원본 답변", reply.getContent());
        verify(selections).save(any(ChatFeedbackSelection.class));
        verify(invalidator).invalidate(1L, 11L);
    }

    @Test
    void nullCandidateRestoresOriginal() {
        reply.changeFeedbackApplied(true);
        ChatFeedbackSelection current = mock(ChatFeedbackSelection.class);
        when(selections.findByOriginalMessageId(11L)).thenReturn(Optional.of(current));

        ChatSelectionResponse response = service.select(7L, 1L, 11L, null, null);

        assertEquals(new ChatSelectionResponse("11", null, "원본 답변", false), response);
        assertFalse(reply.isCurrent());
        verify(selections).delete(current);
        verify(invalidator).invalidate(1L, 11L);
    }

    @Test
    void candidateOfAnotherMessageIsRejected() {
        assertThrows(CandidateMismatchException.class, () -> service.select(7L, 1L, 11L, 999L, "더 좋아요"));

        verify(selections, never()).save(any());
        verify(invalidator, never()).invalidate(any(), any());
    }
}
