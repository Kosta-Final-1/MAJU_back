package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.dto.ChatChunkMessage;
import web.mvc.maju_back.chat.dto.ChatChunkSource;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;

/** ChatChunkReader의 빈 구간 우선 읽기·열린 끝 읽기·선택 후보 반영과 트랜잭션 위치를 확인하는 테스트 */
class ChatChunkReaderTest {

    private static final Long ROOM_ID = 10L;
    private static final List<String> SENDERS = ChatChunkReader.CHUNK_SENDER_TYPES;

    private final ChatEmbbedRepository chatEmbbedRepository = mock(ChatEmbbedRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatChunkReader reader = new ChatChunkReader(
            chatEmbbedRepository, chatMessageRepository, new ChatSelectedContentResolver(chatMessageRepository));

    /** 묶음에 안 들어간 메시지가 없으면 빈 결과이고 메시지를 읽지 않는다. */
    @Test
    void returnsEmptyWhenEverythingCovered() {
        when(chatEmbbedRepository.findFirstUncoveredMessageId(ROOM_ID, SENDERS)).thenReturn(Optional.empty());

        ChatChunkSource source = reader.readPendingMessages(ROOM_ID);

        assertTrue(source.messages().isEmpty());
        verifyNoInteractions(chatMessageRepository);
    }

    /** 뒤에 묶음이 없으면 열린 끝: 첫 미처리 메시지부터 최대 200개를 읽는다. */
    @Test
    void readsOpenTailFromFirstUncoveredMessage() {
        when(chatEmbbedRepository.findFirstUncoveredMessageId(ROOM_ID, SENDERS)).thenReturn(Optional.of(41L));
        when(chatEmbbedRepository.findNextChunkStart(ROOM_ID, 41L)).thenReturn(Optional.empty());
        when(chatMessageRepository.findChunkCandidates(any(), any(), any(), any())).thenReturn(List.of());

        ChatChunkSource source = reader.readPendingMessages(ROOM_ID);

        assertFalse(source.closedRange());
        verify(chatMessageRepository).findChunkCandidates(ROOM_ID, 40L, SENDERS, PageRequest.of(0, 200));
    }

    /** 뒤에 묶음이 있으면 닫힌 빈 구간: 다음 묶음 시작 직전까지만 읽고 closedRange=true다. */
    @Test
    void readsClosedGapUpToNextChunk() {
        when(chatEmbbedRepository.findFirstUncoveredMessageId(ROOM_ID, SENDERS)).thenReturn(Optional.of(21L));
        when(chatEmbbedRepository.findNextChunkStart(ROOM_ID, 21L)).thenReturn(Optional.of(41L));
        when(chatMessageRepository.findMessagesInRange(any(), any(), any(), any())).thenReturn(List.of());

        ChatChunkSource source = reader.readPendingMessages(ROOM_ID);

        assertTrue(source.closedRange());
        verify(chatMessageRepository).findMessagesInRange(ROOM_ID, 21L, 40L, SENDERS);
    }

    /** 읽은 메시지는 순서를 지키고, 선택된 후보가 있으면 내용을 후보로 바꾼다. */
    @Test
    void convertsMessagesWithSelectedContent() {
        when(chatEmbbedRepository.findFirstUncoveredMessageId(ROOM_ID, SENDERS)).thenReturn(Optional.of(41L));
        when(chatEmbbedRepository.findNextChunkStart(ROOM_ID, 41L)).thenReturn(Optional.empty());
        // thenReturn 안에서 mock을 만들면 스텁 설정이 꼬이므로 목록을 먼저 만든다.
        List<ChatMessage> messages = List.of(message(41L, "USER", "질문", false), message(42L, "PERSONA", "원래 답", true));
        when(chatMessageRepository.findChunkCandidates(any(), any(), any(), any())).thenReturn(messages);
        ChatSelectedContentRow row = mock(ChatSelectedContentRow.class);
        when(row.getMessageId()).thenReturn(42L);
        when(row.getContent()).thenReturn("고친 답");
        when(chatMessageRepository.findSelectedContents(List.of(42L))).thenReturn(List.of(row));

        ChatChunkSource source = reader.readPendingMessages(ROOM_ID);

        assertEquals(ROOM_ID, source.chatRoomId());
        assertEquals(List.of(new ChatChunkMessage(41L, "USER", "질문"), new ChatChunkMessage(42L, "PERSONA", "고친 답")),
                source.messages());
    }

    /** DB 읽기는 읽기 전용 트랜잭션 안에서 한다. */
    @Test
    void readsInReadOnlyTransaction() throws NoSuchMethodException {
        Transactional transactional = ChatChunkReader.class
                .getMethod("readPendingMessages", Long.class)
                .getAnnotation(Transactional.class);

        assertTrue(transactional != null && transactional.readOnly());
    }

    // 테스트용 메시지를 만든다.
    private ChatMessage message(Long id, String senderType, String content, boolean current) {
        ChatMessage message = mock(ChatMessage.class);
        when(message.getId()).thenReturn(id);
        when(message.getSenderType()).thenReturn(senderType);
        when(message.getContent()).thenReturn(content);
        when(message.isCurrent()).thenReturn(current);
        return message;
    }
}
