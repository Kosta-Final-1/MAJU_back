package web.mvc.maju_back.chat.service;

import web.mvc.maju_back.image.repository.ImageRepository;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatMessageSearchResponse;
import web.mvc.maju_back.chat.exception.InvalidCursorException;
import web.mvc.maju_back.chat.exception.InvalidQueryException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ChatMessageServiceSearchTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReplyService chatReplyService = mock(ChatReplyService.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final ChatMessageService service = new ChatMessageService(
            chatRoomRepository, chatMessageRepository, chatReplyService, chatReadPositionRepository, entityManager,
            new ChatSelectedContentResolver(chatMessageRepository), transactionTemplate, mock(ImageRepository.class));

    /** 테스트용 메시지를 만듭니다. id는 DB가 정하는 값이라 직접 넣습니다. */
    private ChatMessage message(long id, String content) {
        ChatMessage message = ChatMessage.builder()
                .senderType("USER")
                .messageType("TEXT")
                .content(content)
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
    void searchTrimsExtraItemAndReturnsNextCursor() {
        // 준비: size가 2인데 저장소는 3개를 돌려줌(size+1개 조회) → 더 있다는 뜻
        givenMyRoom();
        when(chatMessageRepository.findByChatRoomIdAndStatusTrueAndMessageTypeAndSenderTypeInAndContentContainingIgnoreCaseOrderByIdDesc(
                eq(1L), eq("TEXT"), eq(List.of("USER", "PERSONA")), eq("바다"), any(Pageable.class)))
                .thenReturn(List.of(message(30L, "바다 노을"), message(20L, "바다"), message(10L, "바다 여행")));

        // 실행
        ChatMessageSearchResponse response = service.searchMessages(7L, 1L, "바다", null, 2);

        // 확인: 2개만 남고, 다음 커서는 이번 페이지의 마지막(가장 오래된) 번호
        assertEquals(2, response.items().size());
        assertEquals("30", response.items().get(0).messageId());
        assertEquals(true, response.hasMore());
        assertEquals("20", response.nextCursor());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void blankKeywordIsRejected(String keyword) {
        assertThrows(InvalidQueryException.class, () -> service.searchMessages(7L, 1L, keyword, null, 20));
        verifyNoInteractions(chatRoomRepository, chatMessageRepository);
    }

    @Test
    void tooLongKeywordIsRejected() {
        String keyword = "a".repeat(101);

        assertThrows(InvalidQueryException.class, () -> service.searchMessages(7L, 1L, keyword, null, 20));
        verifyNoInteractions(chatRoomRepository, chatMessageRepository);
    }

    @Test
    void keywordOfExactlyMaxLengthIsAcceptedAndNoMatchReturnsEmptyList() {
        givenMyRoom();
        String keyword = "a".repeat(100);

        ChatMessageSearchResponse response = service.searchMessages(7L, 1L, keyword, null, 20);

        assertEquals(0, response.items().size());
        assertEquals(false, response.hasMore());
        assertEquals(null, response.nextCursor());
    }

    @Test
    void cursorContinuesFromOlderMessagesInTheSameRoom() {
        // 준비: 20번 커서는 이 방의 메시지, 다음 페이지 검색은 20번보다 오래된 1개만 돌려줌
        givenMyRoom();
        when(chatMessageRepository.existsByIdAndChatRoomId(20L, 1L)).thenReturn(true);
        when(chatMessageRepository.findByChatRoomIdAndIdLessThanAndStatusTrueAndMessageTypeAndSenderTypeInAndContentContainingIgnoreCaseOrderByIdDesc(
                eq(1L), eq(20L), eq("TEXT"), eq(List.of("USER", "PERSONA")), eq("바다"), any(Pageable.class)))
                .thenReturn(List.of(message(10L, "바다 여행")));

        // 실행
        ChatMessageSearchResponse response = service.searchMessages(7L, 1L, "바다", "20", 2);

        // 확인: 1개, 더 없음, 다음 커서 없음
        assertEquals(1, response.items().size());
        assertEquals("10", response.items().get(0).messageId());
        assertEquals(false, response.hasMore());
        assertEquals(null, response.nextCursor());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "12x", "1.5"})
    void nonNumericCursorIsRejected(String cursor) {
        givenMyRoom();

        assertThrows(InvalidCursorException.class, () -> service.searchMessages(7L, 1L, "바다", cursor, 20));
        verify(chatMessageRepository, never()).existsByIdAndChatRoomId(anyLong(), anyLong());
    }

    @Test
    void cursorOfAnotherRoomIsRejected() {
        // 준비: 20번 메시지는 이 방(1번)의 것이 아님
        givenMyRoom();
        when(chatMessageRepository.existsByIdAndChatRoomId(20L, 1L)).thenReturn(false);

        assertThrows(InvalidCursorException.class, () -> service.searchMessages(7L, 1L, "바다", "20", 20));
    }

}
