package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatContextSnapshot;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;

/** ChatContextReader의 소유 확인·최근 대화 조회와 트랜잭션 위치를 확인하는 테스트 */
class ChatContextReaderTest {

    private static final Long ROOM_ID = 10L;
    private static final Long MEMBER_ID = 1L;
    private static final Long QUESTION_ID = 100L;
    private static final Long PERSONA_ID = 20L;

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatContextReader reader = new ChatContextReader(
            chatRoomRepository, chatMessageRepository, new ChatSelectedContentResolver(chatMessageRepository));

    /** 방·페르소나 ID를 문자열로 담고, 최신순으로 읽은 대화를 오래된 순서로 뒤집는다. */
    @Test
    void readsSnapshotWithRecentMessagesInOldestFirstOrder() {
        givenAccessibleRoom();
        givenQuestionIsUserMessage(true);
        // 가짜 메시지는 when(...) 밖에서 먼저 만든다. 안에서 만들면 Mockito가 설정 중인 대상을 헷갈린다.
        List<ChatMessage> newestFirst = List.of(message(99L, "PERSONA", "반가워"), message(98L, "USER", "안녕"));
        when(chatMessageRepository.findRecentMessages(eq(ROOM_ID), eq(QUESTION_ID), any(), any()))
                .thenReturn(newestFirst);

        ChatContextSnapshot snapshot = reader.read(ROOM_ID, MEMBER_ID, QUESTION_ID);

        assertEquals("10", snapshot.chatRoomId());
        assertEquals("20", snapshot.personaId());
        assertEquals(List.of("98", "99"),
                snapshot.recentMessages().stream().map(ChatContextMessage::messageId).toList());
    }

    /** 최근 대화는 USER·PERSONA만 최대 40개 요청한다. */
    @Test
    @SuppressWarnings("unchecked")
    void requestsFortyUserAndPersonaMessages() {
        givenAccessibleRoom();
        givenQuestionIsUserMessage(true);
        ArgumentCaptor<Collection<String>> senderTypes = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);

        reader.read(ROOM_ID, MEMBER_ID, QUESTION_ID);

        verify(chatMessageRepository).findRecentMessages(
                eq(ROOM_ID), eq(QUESTION_ID), senderTypes.capture(), pageable.capture());
        assertEquals(List.of("USER", "PERSONA"), List.copyOf(senderTypes.getValue()));
        assertEquals(PageRequest.of(0, 40), pageable.getValue());
    }

    /** 접근할 수 없는 방이면 404 예외를 던지고 대화를 읽지 않는다. */
    @Test
    void rejectsInaccessibleRoom() {
        when(chatRoomRepository.findAccessibleRoom(ROOM_ID, MEMBER_ID, PersonaStatus.ACTIVE, MemberStatus.ACTIVE))
                .thenReturn(Optional.empty());

        assertThrows(ChatRoomNotFoundException.class, () -> reader.read(ROOM_ID, MEMBER_ID, QUESTION_ID));

        verify(chatMessageRepository, never()).findRecentMessages(any(), any(), any(), any());
    }

    /** 질문 메시지가 그 방의 USER 메시지가 아니면 404 예외를 던지고 대화를 읽지 않는다. */
    @Test
    void rejectsQuestionThatIsNotUserMessageOfRoom() {
        givenAccessibleRoom();
        givenQuestionIsUserMessage(false);

        assertThrows(ChatMessageNotFoundException.class, () -> reader.read(ROOM_ID, MEMBER_ID, QUESTION_ID));

        verify(chatMessageRepository, never()).findRecentMessages(any(), any(), any(), any());
    }

    /** DB 읽기 메서드에는 읽기 전용 트랜잭션이 걸려 있어야 한다. */
    @Test
    void readRunsInReadOnlyTransaction() throws NoSuchMethodException {
        Transactional transactional = ChatContextReader.class
                .getMethod("read", Long.class, Long.class, Long.class)
                .getAnnotation(Transactional.class);

        assertTrue(transactional != null && transactional.readOnly());
    }

    // 접근 가능한 방과 그 페르소나를 준비한다.
    private void givenAccessibleRoom() {
        Persona persona = mock(Persona.class);
        when(persona.getId()).thenReturn(PERSONA_ID);
        ChatRoom chatRoom = mock(ChatRoom.class);
        when(chatRoom.getId()).thenReturn(ROOM_ID);
        when(chatRoom.getPersona()).thenReturn(persona);
        when(chatRoomRepository.findAccessibleRoom(ROOM_ID, MEMBER_ID, PersonaStatus.ACTIVE, MemberStatus.ACTIVE))
                .thenReturn(Optional.of(chatRoom));
    }

    // 질문 메시지가 그 방의 USER 메시지인지 여부를 정한다.
    private void givenQuestionIsUserMessage(boolean isUserQuestion) {
        when(chatMessageRepository.existsByIdAndChatRoomIdAndSenderType(QUESTION_ID, ROOM_ID, "USER"))
                .thenReturn(isUserQuestion);
    }

    // 최근 대화용 메시지를 만든다.
    private ChatMessage message(Long id, String senderType, String content) {
        ChatMessage message = mock(ChatMessage.class);
        when(message.getId()).thenReturn(id);
        when(message.getSenderType()).thenReturn(senderType);
        when(message.getContent()).thenReturn(content);
        return message;
    }
}
