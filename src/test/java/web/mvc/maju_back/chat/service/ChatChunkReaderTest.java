package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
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
import web.mvc.maju_back.chat.dto.ChatChunkSource;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;

/** ChatChunkReader의 시작 기준·조회 조건·값 변환과 트랜잭션 위치를 확인하는 테스트 */
class ChatChunkReaderTest {

    private static final Long ROOM_ID = 10L;

    private final ChatEmbbedRepository chatEmbbedRepository = mock(ChatEmbbedRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatChunkReader reader = new ChatChunkReader(chatEmbbedRepository, chatMessageRepository);

    /** 저장된 묶음이 없으면 0 다음부터, 즉 방의 처음부터 읽는다. */
    @Test
    void readsFromBeginningWhenNoChunkSaved() {
        when(chatEmbbedRepository.findLastEndMessageId(ROOM_ID)).thenReturn(Optional.empty());
        when(chatMessageRepository.findChunkCandidates(eq(ROOM_ID), anyLong(), any(), any())).thenReturn(List.of());

        ChatChunkSource source = reader.readPendingMessages(ROOM_ID);

        assertEquals(0L, source.afterMessageId());
        verify(chatMessageRepository).findChunkCandidates(eq(ROOM_ID), eq(0L), any(), any());
    }

    /** 저장된 마지막 묶음의 끝 번호 다음부터 읽는다. */
    @Test
    void readsAfterLastSavedChunk() {
        when(chatEmbbedRepository.findLastEndMessageId(ROOM_ID)).thenReturn(Optional.of(40L));
        when(chatMessageRepository.findChunkCandidates(eq(ROOM_ID), anyLong(), any(), any())).thenReturn(List.of());

        ChatChunkSource source = reader.readPendingMessages(ROOM_ID);

        assertEquals(40L, source.afterMessageId());
        verify(chatMessageRepository).findChunkCandidates(eq(ROOM_ID), eq(40L), any(), any());
    }

    /** USER·PERSONA만, 최대 200개(묶음 20개 × 10)를 요청한다. */
    @Test
    @SuppressWarnings("unchecked")
    void requestsUserAndPersonaWithLimit() {
        when(chatEmbbedRepository.findLastEndMessageId(ROOM_ID)).thenReturn(Optional.empty());
        when(chatMessageRepository.findChunkCandidates(eq(ROOM_ID), anyLong(), any(), any())).thenReturn(List.of());
        ArgumentCaptor<Collection<String>> senderTypes = ArgumentCaptor.forClass(Collection.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);

        reader.readPendingMessages(ROOM_ID);

        verify(chatMessageRepository).findChunkCandidates(eq(ROOM_ID), eq(0L), senderTypes.capture(), pageable.capture());
        assertEquals(List.of("USER", "PERSONA"), List.copyOf(senderTypes.getValue()));
        assertEquals(PageRequest.of(0, 200), pageable.getValue());
    }

    /** 조회한 메시지를 순서 그대로 값 객체로 바꿔 담는다. */
    @Test
    void convertsMessagesInOrder() {
        // thenReturn 안에서 mock을 만들면 스텁 설정이 꼬이므로 목록을 먼저 만든다.
        List<ChatMessage> messages = List.of(message(41L, "USER", "질문"), message(42L, "PERSONA", "답변"));
        when(chatEmbbedRepository.findLastEndMessageId(ROOM_ID)).thenReturn(Optional.of(40L));
        when(chatMessageRepository.findChunkCandidates(eq(ROOM_ID), anyLong(), any(), any())).thenReturn(messages);

        ChatChunkSource source = reader.readPendingMessages(ROOM_ID);

        assertEquals(ROOM_ID, source.chatRoomId());
        assertEquals(2, source.messages().size());
        assertEquals(41L, source.messages().get(0).messageId());
        assertEquals("PERSONA", source.messages().get(1).senderType());
        assertEquals("답변", source.messages().get(1).content());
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
    private ChatMessage message(Long id, String senderType, String content) {
        ChatMessage message = mock(ChatMessage.class);
        when(message.getId()).thenReturn(id);
        when(message.getSenderType()).thenReturn(senderType);
        when(message.getContent()).thenReturn(content);
        return message;
    }
}
