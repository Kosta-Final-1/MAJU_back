package web.mvc.maju_back.chat.service;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatMessageContextResponse;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatMessageContextServiceTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);

    private final ChatMessageContextService service =
            new ChatMessageContextService(chatRoomRepository, chatMessageRepository,
                    new ChatSelectedContentResolver(chatMessageRepository));

    /** 테스트용 메시지를 만듭니다. 응답으로 바꿀 때 방 번호가 필요해서 방도 같이 넣습니다. */
    private ChatMessage message(long id) {
        ChatRoom room = ChatRoom.builder().build();
        ReflectionTestUtils.setField(room, "id", 1L);
        ChatMessage message = ChatMessage.builder()
                .chatRoom(room)
                .senderType("USER")
                .messageType("TEXT")
                .content("메시지 " + id)
                .clientRequestId("req-" + id)
                .build();
        ReflectionTestUtils.setField(message, "id", id);
        return message;
    }

    private void givenMyRoom() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(mock(ChatRoom.class)));
    }

    @Test
    void anchorIsInTheMiddleAndOldestFirst() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(50L, 1L)).thenReturn(Optional.of(message(50L)));
        // before 2, after 2 → 한 개씩 더(3개) 달라고 하고, 실제로 3개씩 돌려줌
        when(chatMessageRepository.findByChatRoomIdAndIdLessThanOrderByIdDesc(eq(1L), eq(50L), any(Pageable.class)))
                .thenReturn(List.of(message(49L), message(48L), message(47L)));
        when(chatMessageRepository.findByChatRoomIdAndIdGreaterThanOrderByIdAsc(eq(1L), eq(50L), any(Pageable.class)))
                .thenReturn(List.of(message(51L), message(52L), message(53L)));

        ChatMessageContextResponse response = service.getMessageContext(7L, 1L, 50L, 2, 2);

        assertEquals("50", response.anchorMessageId());
        assertEquals(5, response.items().size());
        assertEquals("48", response.items().get(0).messageId());
        assertEquals("50", response.items().get(2).messageId());
        assertEquals("52", response.items().get(4).messageId());
        assertEquals(true, response.hasBefore());
        assertEquals(true, response.hasAfter());
    }

    @Test
    void exactlyRequestedCountMeansNoMore() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(50L, 1L)).thenReturn(Optional.of(message(50L)));
        // 앞뒤 1개씩 요청인데 딱 1개씩만 있음 → 더 없음
        when(chatMessageRepository.findByChatRoomIdAndIdLessThanOrderByIdDesc(eq(1L), eq(50L), any(Pageable.class)))
                .thenReturn(List.of(message(49L)));
        when(chatMessageRepository.findByChatRoomIdAndIdGreaterThanOrderByIdAsc(eq(1L), eq(50L), any(Pageable.class)))
                .thenReturn(List.of(message(51L)));

        ChatMessageContextResponse response = service.getMessageContext(7L, 1L, 50L, 1, 1);

        assertEquals(3, response.items().size());
        assertEquals(false, response.hasBefore());
        assertEquals(false, response.hasAfter());
    }

    @Test
    void roomNotOwnedIsNotFound() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.empty());

        assertThrows(ChatRoomNotFoundException.class, () -> service.getMessageContext(7L, 1L, 50L, 10, 10));
        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void anchorNotInRoomIsNotFound() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(50L, 1L)).thenReturn(Optional.empty());

        assertThrows(ChatMessageNotFoundException.class, () -> service.getMessageContext(7L, 1L, 50L, 10, 10));
    }
}
