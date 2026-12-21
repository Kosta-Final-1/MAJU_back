package web.mvc.maju_back.chat.service;

import web.mvc.maju_back.image.repository.ImageRepository;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatMessageListResponse;
import web.mvc.maju_back.chat.exception.InvalidCursorException;
import web.mvc.maju_back.chat.exception.InvalidMessagePositionException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ChatMessageServiceListTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReplyService chatReplyService = mock(ChatReplyService.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final ChatMessageService service = new ChatMessageService(
            chatRoomRepository, chatMessageRepository, chatReplyService, chatReadPositionRepository, entityManager,
            new ChatSelectedContentResolver(chatMessageRepository), transactionTemplate, mock(ImageRepository.class));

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
    void firstPageIsReversedToOldestFirstAndHasNextCursor() {
        // 준비: size 2인데 저장소는 최신순으로 3개(30, 20, 10)를 돌려줌 → 더 있다는 뜻
        givenMyRoom();
        when(chatMessageRepository.findByChatRoomIdOrderByIdDesc(eq(1L), any(Pageable.class)))
                .thenReturn(List.of(message(30L), message(20L), message(10L)));

        // 실행: 기준 없이 첫 페이지
        ChatMessageListResponse response = service.getMessages(7L, 1L, null, null, 2);

        // 확인: 2개만 남고, 화면용으로 오래된 것부터(20, 30), 다음 커서는 이번 페이지에서 가장 오래된 번호
        assertEquals(2, response.items().size());
        assertEquals("20", response.items().get(0).messageId());
        assertEquals("30", response.items().get(1).messageId());
        assertEquals(true, response.hasMore());
        assertEquals("20", response.nextCursor());
    }
    @Test
    void bothBeforeMessageIdAndCursorAreRejected() {
        givenMyRoom();

        assertThrows(InvalidCursorException.class, () -> service.getMessages(7L, 1L, "10", "20", 20));
        verifyNoInteractions(chatMessageRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "12x"})
    void nonNumericBeforeMessageIdIsRejectedAsInvalidPosition(String beforeMessageId) {
        givenMyRoom();

        assertThrows(InvalidMessagePositionException.class, () -> service.getMessages(7L, 1L, beforeMessageId, null, 20));
        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void cursorOfAnotherRoomIsRejected() {
        givenMyRoom();
        when(chatMessageRepository.existsByIdAndChatRoomId(20L, 1L)).thenReturn(false);

        assertThrows(InvalidCursorException.class, () -> service.getMessages(7L, 1L, null, "20", 20));
    }

    @Test
    void exactlySizeMessagesMeansNoNextPage() {
        // 준비: size 2인데 저장소가 딱 2개(20, 10)만 돌려줌 → 더 없음
        givenMyRoom();
        when(chatMessageRepository.findByChatRoomIdOrderByIdDesc(eq(1L), any(Pageable.class)))
                .thenReturn(List.of(message(20L), message(10L)));

        ChatMessageListResponse response = service.getMessages(7L, 1L, null, null, 2);

        assertEquals(2, response.items().size());
        assertEquals("10", response.items().get(0).messageId());
        assertEquals(false, response.hasMore());
        assertEquals(null, response.nextCursor());
    }

    @Test
    void selectedCandidateIsReflectedWithOneBatchQuery() {
        givenMyRoom();
        ChatMessage reply = message(30L);
        reply.changeFeedbackApplied(true);
        ChatSelectedContentRow row = mock(ChatSelectedContentRow.class);
        when(row.getMessageId()).thenReturn(30L);
        when(row.getCandidateId()).thenReturn(501L);
        when(row.getContent()).thenReturn("고친 답");
        when(chatMessageRepository.findByChatRoomIdOrderByIdDesc(eq(1L), any(Pageable.class)))
                .thenReturn(List.of(reply, message(20L)));
        when(chatMessageRepository.findSelectedContents(List.of(30L))).thenReturn(List.of(row));

        ChatMessageListResponse response = service.getMessages(7L, 1L, null, null, 20);

        assertEquals("메시지 20", response.items().get(0).content());
        assertEquals("고친 답", response.items().get(1).content());
        assertEquals("501", response.items().get(1).selectedCandidateId());
        verify(chatMessageRepository, times(1)).findSelectedContents(any());
    }
}
