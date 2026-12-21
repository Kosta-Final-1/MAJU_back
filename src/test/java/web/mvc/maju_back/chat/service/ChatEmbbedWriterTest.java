package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatEmbbed;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatChunk;
import web.mvc.maju_back.chat.dto.ChatChunkMessage;
import web.mvc.maju_back.chat.dto.ChatChunkSource;
import web.mvc.maju_back.chat.dto.ChatEmbbedBatchResult;
import web.mvc.maju_back.chat.dto.ChatEmbbedSaveStatus;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;

/** ChatEmbbedWriter의 방 잠금·재확인·저장 규칙과 트랜잭션 위치를 확인하는 테스트 */
class ChatEmbbedWriterTest {

    private static final Long ROOM_ID = 10L;

    private final EntityManager entityManager = mock(EntityManager.class);
    private final ChatEmbbedRepository chatEmbbedRepository = mock(ChatEmbbedRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatEmbbedWriter writer = new ChatEmbbedWriter(
            entityManager, chatEmbbedRepository, chatMessageRepository, new ChatSelectedContentResolver(chatMessageRepository));

    private final ChatRoom chatRoom = mock(ChatRoom.class);
    // 41~60번 메시지 20개로 만든 묶음 하나
    private final List<ChatChunkMessage> messages = messages(41, 60);
    private final ChatChunkSource source = new ChatChunkSource(ROOM_ID, messages, false);
    private final List<ChatChunk> chunks = List.of(new ChatChunk(41L, 60L, 20, "text"));
    private final List<float[]> embeddings = List.of(vector());

    /** 기본은 저장 가능한 상태: 활성 방, 다른 실행 없음, 원문 그대로 */
    @BeforeEach
    void setUp() {
        when(chatRoom.getStatus()).thenReturn("ACTIVE");
        when(chatRoom.getDeletedAt()).thenReturn(null);
        when(entityManager.find(ChatRoom.class, ROOM_ID, LockModeType.PESSIMISTIC_WRITE)).thenReturn(chatRoom);
        when(chatEmbbedRepository.countOverlapping(ROOM_ID, 41L, 60L)).thenReturn(0L);
        // thenReturn 안에서 mock을 만들면 스텁 설정이 꼬이므로 목록을 먼저 만든다.
        List<ChatMessage> current = entities(messages);
        when(chatMessageRepository.findMessagesInRange(eq(ROOM_ID), anyLong(), anyLong(), any())).thenReturn(current);
    }

    /** 모든 확인을 통과하면 방을 잠그고 묶음 범위와 벡터를 저장한다. */
    @Test
    void savesChunksAfterLockingRoom() {
        ChatEmbbedBatchResult result = writer.save(source, chunks, embeddings);

        assertEquals(ChatEmbbedSaveStatus.SAVED, result.status());
        assertEquals(1, result.savedChunkCount());
        verify(entityManager).find(ChatRoom.class, ROOM_ID, LockModeType.PESSIMISTIC_WRITE);
        ArgumentCaptor<ChatEmbbed> saved = ArgumentCaptor.forClass(ChatEmbbed.class);
        verify(chatEmbbedRepository).save(saved.capture());
        assertEquals(41L, saved.getValue().getStartMessageId());
        assertEquals(60L, saved.getValue().getEndMessageId());
        assertEquals(chatRoom, saved.getValue().getChatRoom());
    }

    /** 원문 재확인은 묶음 첫 시작~마지막 끝 범위를 같은 발신자 조건으로 다시 읽는다. */
    @Test
    void rereadsSameRangeForSourceCheck() {
        writer.save(source, chunks, embeddings);

        verify(chatMessageRepository).findMessagesInRange(ROOM_ID, 41L, 60L, ChatChunkReader.CHUNK_SENDER_TYPES);
    }

    /** 방이 없거나, 삭제됐거나, 비활성이면 저장하지 않는다. */
    @Test
    void skipsUnavailableRoom() {
        when(chatRoom.getDeletedAt()).thenReturn(Instant.now());
        assertSkipped(ChatEmbbedSaveStatus.ROOM_UNAVAILABLE);

        when(chatRoom.getDeletedAt()).thenReturn(null);
        when(chatRoom.getStatus()).thenReturn("INACTIVE");
        assertSkipped(ChatEmbbedSaveStatus.ROOM_UNAVAILABLE);

        when(entityManager.find(ChatRoom.class, ROOM_ID, LockModeType.PESSIMISTIC_WRITE)).thenReturn(null);
        assertSkipped(ChatEmbbedSaveStatus.ROOM_UNAVAILABLE);
    }

    /** 임베딩하는 사이 다른 실행이 같은 범위와 겹치는 묶음을 먼저 저장했으면 저장하지 않는다. */
    @Test
    void skipsWhenAnotherRunSavedFirst() {
        when(chatEmbbedRepository.countOverlapping(ROOM_ID, 41L, 60L)).thenReturn(1L);

        assertSkipped(ChatEmbbedSaveStatus.ALREADY_SAVED);
    }

    /** 선택 후보가 바뀌어 묶음 안 메시지의 내용이 달라졌으면 저장하지 않는다. */
    @Test
    void skipsWhenSelectedCandidateChanged() {
        List<ChatMessage> current = entities(messages);
        when(current.get(1).isCurrent()).thenReturn(true);
        when(chatMessageRepository.findMessagesInRange(eq(ROOM_ID), anyLong(), anyLong(), any())).thenReturn(current);
        ChatSelectedContentRow row = mock(ChatSelectedContentRow.class);
        when(row.getMessageId()).thenReturn(42L);
        when(row.getContent()).thenReturn("새로 선택한 답");
        when(chatMessageRepository.findSelectedContents(List.of(42L))).thenReturn(List.of(row));

        assertSkipped(ChatEmbbedSaveStatus.SOURCE_CHANGED);
    }

    /** 묶음 안의 메시지 내용이 바뀌었으면 저장하지 않는다. */
    @Test
    void skipsWhenContentChanged() {
        List<ChatChunkMessage> changed = new ArrayList<>(messages);
        changed.set(5, new ChatChunkMessage(46L, "PERSONA", "수정된 답변"));
        List<ChatMessage> current = entities(changed);
        when(chatMessageRepository.findMessagesInRange(eq(ROOM_ID), anyLong(), anyLong(), any())).thenReturn(current);

        assertSkipped(ChatEmbbedSaveStatus.SOURCE_CHANGED);
    }

    /** 묶음 안의 메시지가 빠졌으면(실패 처리·삭제 등) 저장하지 않는다. */
    @Test
    void skipsWhenMessageRemoved() {
        List<ChatMessage> current = entities(messages.subList(1, messages.size()));
        when(chatMessageRepository.findMessagesInRange(eq(ROOM_ID), anyLong(), anyLong(), any())).thenReturn(current);

        assertSkipped(ChatEmbbedSaveStatus.SOURCE_CHANGED);
    }

    /** 묶음과 벡터 개수가 다르면 거부한다. */
    @Test
    void rejectsMismatchedSizes() {
        assertThrows(IllegalArgumentException.class, () -> writer.save(source, chunks, List.of()));
        assertThrows(IllegalArgumentException.class, () -> writer.save(source, List.of(), List.of()));
    }

    /** 저장은 쓰기 트랜잭션 안에서 한다. */
    @Test
    void savesInWriteTransaction() throws NoSuchMethodException {
        Transactional transactional = ChatEmbbedWriter.class
                .getMethod("save", ChatChunkSource.class, List.class, List.class)
                .getAnnotation(Transactional.class);

        assertTrue(transactional != null && !transactional.readOnly());
    }

    // 저장하지 않고 기대한 상태로 끝나는지 확인한다.
    private void assertSkipped(ChatEmbbedSaveStatus expected) {
        ChatEmbbedBatchResult result = writer.save(source, chunks, embeddings);

        assertEquals(expected, result.status());
        assertEquals(0, result.savedChunkCount());
        verify(chatEmbbedRepository, never()).save(any());
    }

    // from~to 번호의 USER·PERSONA 교대 메시지를 만든다.
    private static List<ChatChunkMessage> messages(long from, long to) {
        List<ChatChunkMessage> result = new ArrayList<>();
        for (long id = from; id <= to; id++) {
            boolean user = (id - from) % 2 == 0;
            result.add(new ChatChunkMessage(id, user ? "USER" : "PERSONA", (user ? "질문 " : "답변 ") + id));
        }
        return result;
    }

    // 값 객체와 같은 내용을 돌려주는 메시지 엔티티 mock을 만든다.
    private static List<ChatMessage> entities(List<ChatChunkMessage> values) {
        List<ChatMessage> result = new ArrayList<>();
        for (ChatChunkMessage value : values) {
            ChatMessage message = mock(ChatMessage.class);
            when(message.getId()).thenReturn(value.messageId());
            when(message.getSenderType()).thenReturn(value.senderType());
            when(message.getContent()).thenReturn(value.content());
            result.add(message);
        }
        return result;
    }

    // 1024차원 테스트 벡터를 만든다.
    private static float[] vector() {
        float[] vector = new float[ChatEmbbed.EMBEDDING_DIMENSIONS];
        Arrays.fill(vector, 0.1f);
        return vector;
    }
}
