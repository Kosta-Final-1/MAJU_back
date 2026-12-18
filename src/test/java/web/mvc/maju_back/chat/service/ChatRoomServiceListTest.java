package web.mvc.maju_back.chat.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import web.mvc.maju_back.chat.domain.ChatReadPosition;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatRoomListResponse;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChatRoomServiceListTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final PersonaRepository personaRepository = mock(PersonaRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);

    private final ChatRoomService service = new ChatRoomService(
            chatRoomRepository, personaRepository, chatMessageRepository, chatReadPositionRepository);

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
}