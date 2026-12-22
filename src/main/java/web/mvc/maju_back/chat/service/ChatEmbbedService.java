package web.mvc.maju_back.chat.service;

import java.util.ArrayList;
import java.util.List;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import web.mvc.maju_back.chat.client.EmbeddingClient;
import web.mvc.maju_back.chat.client.EmbeddingInput;
import web.mvc.maju_back.chat.client.EmbeddingVector;
import web.mvc.maju_back.chat.dto.ChatChunk;
import web.mvc.maju_back.chat.dto.ChatChunkSource;
import web.mvc.maju_back.chat.dto.ChatEmbbedBatchResult;
import web.mvc.maju_back.chat.dto.ChatEmbbedSaveStatus;

/**
 * M-02: 한 방의 아직 묶지 않은 대화를 묶고, 임베딩한 뒤 저장합니다.
 * 읽기(ChatChunkReader)와 저장(ChatEmbbedWriter)만 각자 짧은 트랜잭션을 쓰고,
 * 임베딩 서버를 호출하는 동안에는 DB 트랜잭션·잠금을 잡지 않습니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatEmbbedService {

    // 시작값입니다. bge-m3 입력 한도(8192토큰) 안에 들도록 임베딩에 보낼 묶음 텍스트를 이 글자 수에서 자릅니다.
    // 저장 범위는 묶음 전체 그대로라, 검색 결과에서는 원문 전체를 다시 읽습니다.
    public static final int MAX_EMBEDDING_TEXT_LENGTH = 4000;

    private final ChatChunkReader chatChunkReader;
    private final ChatChunkBuilder chatChunkBuilder;
    private final EmbeddingClient embeddingClient;
    private final ChatEmbbedWriter chatEmbbedWriter;

    /**
     * 방의 아직 묶지 않은 대화(지워진 중간 묶음 자리 먼저)를 최대 10묶음까지 벡터로 만들어 저장합니다.
     * 임베딩 실패는 EmbeddingFailedException으로 그대로 던지며, 그때는 아무것도 저장하지 않습니다.
     */
    public ChatEmbbedBatchResult embedPendingChunks(Long roomId) {
        ChatChunkSource source = chatChunkReader.readPendingMessages(roomId);
        List<ChatChunk> chunks = limit(source.closedRange()
                ? chatChunkBuilder.buildClosed(source.messages())
                : chatChunkBuilder.build(source.messages()));
        if (chunks.isEmpty()) {
            return ChatEmbbedBatchResult.skipped(roomId, ChatEmbbedSaveStatus.NOTHING_TO_SAVE);
        }

        List<float[]> embeddings = embed(chunks);
        ChatEmbbedBatchResult result = chatEmbbedWriter.save(source, chunks, embeddings);
        log.debug("대화 묶음 저장 roomId={}, status={}, savedChunkCount={}",
                roomId, result.status(), result.savedChunkCount());
        return result;
    }

    // 한 번에 저장할 묶음 수를 최대 10개로 제한한다. 나머지는 다음 실행에서 처리한다.
    private List<ChatChunk> limit(List<ChatChunk> chunks) {
        return chunks.size() > ChatChunkReader.MAX_CHUNKS_PER_RUN
                ? chunks.subList(0, ChatChunkReader.MAX_CHUNKS_PER_RUN)
                : chunks;
    }

    // 묶음을 32개씩 나눠 임베딩하고, 묶음과 같은 순서의 벡터 목록을 돌려준다.
    private List<float[]> embed(List<ChatChunk> chunks) {
        List<float[]> embeddings = new ArrayList<>(chunks.size());
        for (int from = 0; from < chunks.size(); from += EmbeddingClient.MAX_DOCUMENT_BATCH_SIZE) {
            int to = Math.min(from + EmbeddingClient.MAX_DOCUMENT_BATCH_SIZE, chunks.size());
            List<EmbeddingInput> inputs = new ArrayList<>(to - from);
            for (int i = from; i < to; i++) {
                inputs.add(new EmbeddingInput(String.valueOf(i), truncate(chunks.get(i).text())));
            }
            for (EmbeddingVector vector : embeddingClient.embedDocuments(inputs)) {
                embeddings.add(vector.embedding());
            }
        }
        return embeddings;
    }

    // 텍스트를 최대 글자 수까지만 남긴다. 이모지처럼 두 칸을 쓰는 글자를 반으로 자르지 않는다.
    static String truncate(String text) {
        if (text.length() <= MAX_EMBEDDING_TEXT_LENGTH) {
            return text;
        }
        int end = MAX_EMBEDDING_TEXT_LENGTH;
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end);
    }
}
