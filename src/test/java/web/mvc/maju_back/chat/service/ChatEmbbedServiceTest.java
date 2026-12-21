package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.client.EmbeddingClient;
import web.mvc.maju_back.chat.client.EmbeddingInput;
import web.mvc.maju_back.chat.client.EmbeddingVector;
import web.mvc.maju_back.chat.dto.ChatChunk;
import web.mvc.maju_back.chat.dto.ChatChunkMessage;
import web.mvc.maju_back.chat.dto.ChatChunkSource;
import web.mvc.maju_back.chat.dto.ChatEmbbedBatchResult;
import web.mvc.maju_back.chat.dto.ChatEmbbedSaveStatus;
import web.mvc.maju_back.chat.exception.EmbeddingFailedException;

/** ChatEmbbedService의 읽기→묶기→임베딩→저장 순서, 묶음 수 제한, 글자 수 자르기를 확인하는 테스트 */
class ChatEmbbedServiceTest {

    private static final Long ROOM_ID = 10L;

    private final ChatChunkReader reader = mock(ChatChunkReader.class);
    private final EmbeddingClient embeddingClient = mock(EmbeddingClient.class);
    private final ChatEmbbedWriter writer = mock(ChatEmbbedWriter.class);
    private final ChatEmbbedService service =
            new ChatEmbbedService(reader, new ChatChunkBuilder(), embeddingClient, writer);

    /** 묶을 만큼 쌓이지 않았으면 임베딩도 저장도 하지 않는다. */
    @Test
    void doesNothingWhenNoCompleteChunk() {
        when(reader.readPendingMessages(ROOM_ID)).thenReturn(source(conversation(1, 9)));

        ChatEmbbedBatchResult result = service.embedPendingChunks(ROOM_ID);

        assertEquals(ChatEmbbedSaveStatus.NOTHING_TO_SAVE, result.status());
        verifyNoInteractions(embeddingClient, writer);
    }

    /** 묶음을 순서대로 임베딩하고, 같은 순서의 벡터로 저장을 맡긴다. */
    @Test
    @SuppressWarnings("unchecked")
    void embedsChunksAndSavesInOrder() {
        ChatChunkSource source = source(conversation(1, 20));
        when(reader.readPendingMessages(ROOM_ID)).thenReturn(source);
        float[] first = {1f};
        float[] second = {2f};
        when(embeddingClient.embedDocuments(any()))
                .thenReturn(List.of(new EmbeddingVector("0", first), new EmbeddingVector("1", second)));
        ChatEmbbedBatchResult saved = new ChatEmbbedBatchResult(ROOM_ID, ChatEmbbedSaveStatus.SAVED, 2);
        when(writer.save(any(), any(), any())).thenReturn(saved);

        assertSame(saved, service.embedPendingChunks(ROOM_ID));

        ArgumentCaptor<List<EmbeddingInput>> inputs = ArgumentCaptor.forClass(List.class);
        verify(embeddingClient).embedDocuments(inputs.capture());
        assertEquals("0", inputs.getValue().get(0).inputId());
        assertEquals("1", inputs.getValue().get(1).inputId());
        assertTrue(inputs.getValue().get(0).text().startsWith("USER: 질문 1\nPERSONA: 답변 2"));

        ArgumentCaptor<List<ChatChunk>> chunks = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<float[]>> embeddings = ArgumentCaptor.forClass(List.class);
        verify(writer).save(org.mockito.ArgumentMatchers.eq(source), chunks.capture(), embeddings.capture());
        assertEquals(2, chunks.getValue().size());
        assertEquals(21L, chunks.getValue().get(1).startMessageId());
        assertSame(first, embeddings.getValue().get(0));
        assertSame(second, embeddings.getValue().get(1));
    }

    /** 한 번에 최대 10묶음만 임베딩·저장한다. */
    @Test
    @SuppressWarnings("unchecked")
    void limitsChunksPerRun() {
        when(reader.readPendingMessages(ROOM_ID)).thenReturn(source(conversation(1, 120)));
        when(embeddingClient.embedDocuments(any())).thenAnswer(invocation -> {
            List<EmbeddingInput> inputs = invocation.getArgument(0);
            return inputs.stream().map(input -> new EmbeddingVector(input.inputId(), new float[]{0f})).toList();
        });
        when(writer.save(any(), any(), any()))
                .thenReturn(new ChatEmbbedBatchResult(ROOM_ID, ChatEmbbedSaveStatus.SAVED, ChatChunkReader.MAX_CHUNKS_PER_RUN));

        service.embedPendingChunks(ROOM_ID);

        ArgumentCaptor<List<EmbeddingInput>> inputs = ArgumentCaptor.forClass(List.class);
        verify(embeddingClient).embedDocuments(inputs.capture());
        assertEquals(ChatChunkReader.MAX_CHUNKS_PER_RUN, inputs.getValue().size());
        ArgumentCaptor<List<ChatChunk>> chunks = ArgumentCaptor.forClass(List.class);
        verify(writer).save(any(), chunks.capture(), any());
        assertEquals(ChatChunkReader.MAX_CHUNKS_PER_RUN, chunks.getValue().size());
    }

    /** 닫힌 빈 구간이면 20개 미만이어도 묶어서 저장한다. */
    @Test
    @SuppressWarnings("unchecked")
    void embedsClosedGapShorterThanChunkSize() {
        when(reader.readPendingMessages(ROOM_ID)).thenReturn(new ChatChunkSource(ROOM_ID, conversation(21, 9), true));
        when(embeddingClient.embedDocuments(any())).thenReturn(List.of(new EmbeddingVector("0", new float[]{0f})));
        when(writer.save(any(), any(), any())).thenReturn(new ChatEmbbedBatchResult(ROOM_ID, ChatEmbbedSaveStatus.SAVED, 1));

        service.embedPendingChunks(ROOM_ID);

        ArgumentCaptor<List<ChatChunk>> chunks = ArgumentCaptor.forClass(List.class);
        verify(writer).save(any(), chunks.capture(), any());
        assertEquals(1, chunks.getValue().size());
        assertEquals(18, chunks.getValue().getFirst().messageCount());
    }

    /** 임베딩이 실패하면 예외를 그대로 던지고 저장하지 않는다. */
    @Test
    void doesNotSaveWhenEmbeddingFails() {
        when(reader.readPendingMessages(ROOM_ID)).thenReturn(source(conversation(1, 10)));
        when(embeddingClient.embedDocuments(any())).thenThrow(new EmbeddingFailedException("down", true));

        assertThrows(EmbeddingFailedException.class, () -> service.embedPendingChunks(ROOM_ID));
        verify(writer, never()).save(any(), any(), any());
    }

    /** 긴 텍스트는 최대 글자 수에서 자르고, 짧은 텍스트는 그대로 둔다. */
    @Test
    void truncatesLongText() {
        String longText = "가".repeat(ChatEmbbedService.MAX_EMBEDDING_TEXT_LENGTH + 100);

        assertEquals(ChatEmbbedService.MAX_EMBEDDING_TEXT_LENGTH, ChatEmbbedService.truncate(longText).length());
        assertEquals("짧은 글", ChatEmbbedService.truncate("짧은 글"));
    }

    /** 자르는 위치가 이모지 가운데면 이모지 앞에서 자른다. */
    @Test
    void doesNotSplitSurrogatePair() {
        String text = "가".repeat(ChatEmbbedService.MAX_EMBEDDING_TEXT_LENGTH - 1) + "😀" + "끝";

        String truncated = ChatEmbbedService.truncate(text);

        assertEquals(ChatEmbbedService.MAX_EMBEDDING_TEXT_LENGTH - 1, truncated.length());
        assertTrue(!Character.isHighSurrogate(truncated.charAt(truncated.length() - 1)));
    }

    /** 임베딩 서버를 부르는 서비스에는 트랜잭션을 걸지 않는다. */
    @Test
    void hasNoTransaction() throws NoSuchMethodException {
        assertEquals(null, ChatEmbbedService.class.getAnnotation(Transactional.class));
        assertEquals(null, ChatEmbbedService.class
                .getMethod("embedPendingChunks", Long.class).getAnnotation(Transactional.class));
    }

    // 읽기 결과를 만든다.
    private ChatChunkSource source(List<ChatChunkMessage> messages) {
        return new ChatChunkSource(ROOM_ID, messages, false);
    }

    // 완료된 턴 turns개(메시지 turns×2개)를 firstId부터 만든다.
    private List<ChatChunkMessage> conversation(long firstId, int turns) {
        List<ChatChunkMessage> messages = new ArrayList<>();
        long id = firstId;
        for (int i = 0; i < turns; i++) {
            messages.add(new ChatChunkMessage(id, "USER", "질문 " + id));
            id++;
            messages.add(new ChatChunkMessage(id, "PERSONA", "답변 " + id));
            id++;
        }
        return messages;
    }
}
