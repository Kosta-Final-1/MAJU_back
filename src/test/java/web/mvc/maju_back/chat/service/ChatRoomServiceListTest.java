package web.mvc.maju_back.chat.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import web.mvc.maju_back.chat.domain.ChatReadPosition;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatRoomListResponse;
import web.mvc.maju_back.chat.exception.InvalidCursorException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatRoomServiceListTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final PersonaRepository personaRepository = mock(PersonaRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);

    private final ChatRoomService service = new ChatRoomService(
            chatRoomRepository, personaRepository, chatMessageRepository, chatReadPositionRepository,
            new ChatSelectedContentResolver(chatMessageRepository));

    /** 테스트용 방을 만듭니다. 번호와 수정 시각을 받습니다. */
    private ChatRoom room(long id, Instant updatedAt) {
        Persona persona = mock(Persona.class);
        when(persona.getId()).thenReturn(5L);

        ChatRoom room = mock(ChatRoom.class);
        when(room.getId()).thenReturn(id);
        when(room.getPersona()).thenReturn(persona);
        when(room.getStatus()).thenReturn("ACTIVE");
        when(room.getUpdatedAt()).thenReturn(updatedAt);
        return room;
    }

    @Test
    void emptyListHasNoNextPage() {
        when(chatRoomRepository.findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                eq(7L), any(Pageable.class))).thenReturn(List.of());

        ChatRoomListResponse response = service.getRooms(7L, null, 20);

        assertEquals(0, response.items().size());
        assertEquals(false, response.hasMore());
        assertNull(response.nextCursor());
    }

    @Test
    void roomWithoutMessagesHasNullLastMessageAndZeroUnread() {
        ChatRoom room = room(1L, Instant.parse("2026-12-18T00:00:00Z"));
        when(chatRoomRepository.findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                eq(7L), any(Pageable.class))).thenReturn(List.of(room));
        when(chatReadPositionRepository.findAllByIdChatRoomId(1L)).thenReturn(List.of());
        when(chatMessageRepository.countByChatRoomIdAndSenderTypeAndStatusTrueAndIdGreaterThan(1L, "PERSONA", 0L))
                .thenReturn(0L);
        when(chatMessageRepository.findFirstByChatRoomIdAndStatusTrueOrderByIdDesc(1L)).thenReturn(Optional.empty());

        ChatRoomListResponse response = service.getRooms(7L, null, 20);

        assertEquals(1, response.items().size());
        assertEquals("1", response.items().get(0).chatRoomId());
        assertEquals("5", response.items().get(0).personaId());
        assertEquals("0", response.items().get(0).lastReadMessageId());
        assertNull(response.items().get(0).lastMessage());
        assertEquals(0L, response.items().get(0).unreadCount());
    }

    @Test
    void unreadCountAndLastReadIdComeFromReadPosition() {
        ChatRoom room = room(1L, Instant.parse("2026-12-18T00:00:00Z"));
        when(chatRoomRepository.findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                eq(7L), any(Pageable.class))).thenReturn(List.of(room));
        when(chatReadPositionRepository.findAllByIdChatRoomId(1L))
                .thenReturn(List.of(new ChatReadPosition(1L, 9L)));
        when(chatMessageRepository.countByChatRoomIdAndSenderTypeAndStatusTrueAndIdGreaterThan(1L, "PERSONA", 9L))
                .thenReturn(3L);
        when(chatMessageRepository.findFirstByChatRoomIdAndStatusTrueOrderByIdDesc(1L)).thenReturn(Optional.empty());

        ChatRoomListResponse response = service.getRooms(7L, null, 20);

        assertEquals("9", response.items().get(0).lastReadMessageId());
        assertEquals(3L, response.items().get(0).unreadCount());
    }

    @Test
    void extraRoomMeansHasMoreAndNextCursorFromLastSentRoom() {
        ChatRoom first = room(2L, Instant.parse("2026-12-18T00:00:00Z"));
        ChatRoom second = room(1L, Instant.parse("2026-12-17T00:00:00Z"));
        when(chatRoomRepository.findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                eq(7L), any(Pageable.class))).thenReturn(List.of(first, second));

        // size 1인데 2개가 돌아오면 "다음 페이지가 있다"는 뜻
        ChatRoomListResponse response = service.getRooms(7L, null, 1);

        assertEquals(1, response.items().size());
        assertEquals(true, response.hasMore());
        assertEquals("2026-12-18T00:00:00Z_2", response.nextCursor());
    }

    @Test
    void exactlySizeRoomsMeansNoNextPage() {
        ChatRoom only = room(1L, Instant.parse("2026-12-18T00:00:00Z"));
        when(chatRoomRepository.findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                eq(7L), any(Pageable.class))).thenReturn(List.of(only));

        ChatRoomListResponse response = service.getRooms(7L, null, 1);

        assertEquals(1, response.items().size());
        assertEquals(false, response.hasMore());
        assertNull(response.nextCursor());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "2026-12-18T00:00:00Z", "not-a-time_1", "2026-12-18T00:00:00Z_x"})
    void invalidCursorIsRejected(String cursor) {
        assertThrows(InvalidCursorException.class, () -> service.getRooms(7L, cursor, 20));
    }

    @Test
    void validCursorLoadsNextPageAfterThatRoom() {
        ChatRoom older = room(1L, Instant.parse("2026-12-17T00:00:00Z"));
        when(chatRoomRepository.findNextPage(eq(7L), eq(Instant.parse("2026-12-18T00:00:00Z")), eq(2L), any(Pageable.class)))
                .thenReturn(List.of(older));

        ChatRoomListResponse response = service.getRooms(7L, "2026-12-18T00:00:00Z_2", 20);

        assertEquals(1, response.items().size());
        assertEquals("1", response.items().get(0).chatRoomId());
    }

    @Test
    void selectedCandidateIsReflectedInLastMessagesWithOneBatchQuery() {
        ChatRoom first = room(1L, Instant.parse("2026-12-18T00:00:00Z"));
        ChatRoom second = room(2L, Instant.parse("2026-12-17T00:00:00Z"));
        when(chatRoomRepository
                .findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                        eq(7L), any(Pageable.class))).thenReturn(List.of(first, second));
        when(chatMessageRepository.findFirstByChatRoomIdAndStatusTrueOrderByIdDesc(1L))
                .thenReturn(Optional.of(lastReply(1L, 10L, "원본", true)));
        when(chatMessageRepository.findFirstByChatRoomIdAndStatusTrueOrderByIdDesc(2L))
                .thenReturn(Optional.of(lastReply(2L, 20L, "원본2", true)));
        ChatSelectedContentRow row = mock(ChatSelectedContentRow.class);
        when(row.getMessageId()).thenReturn(10L);
        when(row.getCandidateId()).thenReturn(501L);
        when(row.getContent()).thenReturn("고친 답");
        when(chatMessageRepository.findSelectedContents(any())).thenReturn(List.of(row));

        ChatRoomListResponse response = service.getRooms(7L, null, 20);

        assertEquals("고친 답", response.items().get(0).lastMessage().content());
        assertEquals("501", response.items().get(0).lastMessage().selectedCandidateId());
        assertEquals("원본2", response.items().get(1).lastMessage().content());
        assertNull(response.items().get(1).lastMessage().selectedCandidateId());
        verify(chatMessageRepository, times(1)).findSelectedContents(any());
    }

    // 선택 여부(current)를 정할 수 있는 마지막 답변을 만듭니다.
    private ChatMessage lastReply(long roomId, long id, String content, boolean current) {
        ChatRoom chatRoom = ChatRoom.builder().build();
        ReflectionTestUtils.setField(chatRoom, "id", roomId);
        ChatMessage message = ChatMessage.builder().chatRoom(chatRoom).senderType("PERSONA").messageType("TEXT")
                .content(content).clientRequestId("req-" + id).build();
        ReflectionTestUtils.setField(message, "id", id);
        message.changeFeedbackApplied(current);
        return message;
    }
}
