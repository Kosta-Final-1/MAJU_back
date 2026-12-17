package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.client.EmbeddingClient;
import web.mvc.maju_back.chat.dto.ChatContextChunk;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatContextRequest;
import web.mvc.maju_back.chat.dto.ChatContextResponse;
import web.mvc.maju_back.chat.dto.ChatContextSnapshot;
import web.mvc.maju_back.chat.dto.RetrievalStatus;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.EmbeddingFailedException;

/** ChatContextService의 읽기→질문 임베딩→검색→예산 적용 순서와 상태값, 트랜잭션 없음을 확인하는 테스트 */
class ChatContextServiceTest {

    private static final float[] QUERY_VECTOR = {0.1f};

    private final ChatContextReader chatContextReader = mock(ChatContextReader.class);
    private final EmbeddingClient embeddingClient = mock(EmbeddingClient.class);
    private final ChatChunkSearcher chatChunkSearcher = mock(ChatChunkSearcher.class);
    private final ChatContextService chatContextService = new ChatContextService(
            chatContextReader, embeddingClient, chatChunkSearcher, new ChatContextTextBuilder());

    private final List<ChatContextMessage> recentMessages = List.of(new ChatContextMessage("98", "USER", "안녕"));

    /** 관련 묶음을 찾으면 SUCCESS와 참고 텍스트를 담는다. 최근 대화 번호는 검색 제외 대상으로 넘긴다. */
    @Test
    void buildsSuccessResponseWithRelatedChunks() {
        givenSnapshot();
        when(embeddingClient.embedQuery("질문")).thenReturn(QUERY_VECTOR);
        ChatContextChunk chunk = ChatContextChunk.builder()
                .chunkId("7").startMessageId("41").endMessageId("60").content("USER: 예전 이야기").score(0.8).build();
        when(chatChunkSearcher.search(10L, 100L, QUERY_VECTOR, 5, Set.of("98"))).thenReturn(List.of(chunk));

        ChatContextResponse response = chatContextService.buildContext(10L, request());

        assertEquals("10", response.chatRoomId());
        assertEquals("20", response.personaId());
        assertEquals(RetrievalStatus.SUCCESS, response.retrievalStatus());
        assertEquals(recentMessages, response.recentMessages());
        assertEquals(List.of(chunk), response.relatedChunks());
        assertEquals("[과거 대화]\nUSER: 예전 이야기", response.contextText());
        assertFalse(response.truncated());
    }

    /** 관련 묶음이 없으면 NO_MATCH와 빈 참고 텍스트다. */
    @Test
    void buildsNoMatchResponse() {
        givenSnapshot();
        when(embeddingClient.embedQuery("질문")).thenReturn(QUERY_VECTOR);
        when(chatChunkSearcher.search(any(), any(), any(), any(Integer.class), any())).thenReturn(List.of());

        ChatContextResponse response = chatContextService.buildContext(10L, request());

        assertEquals(RetrievalStatus.NO_MATCH, response.retrievalStatus());
        assertEquals(List.of(), response.relatedChunks());
        assertEquals("", response.contextText());
        assertEquals(recentMessages, response.recentMessages());
    }

    /** 질문 임베딩이 실패하면 검색하지 않고 최근 대화만 담아 UNAVAILABLE로 응답한다. */
    @Test
    void buildsUnavailableResponseWhenEmbeddingFails() {
        givenSnapshot();
        when(embeddingClient.embedQuery("질문")).thenThrow(new EmbeddingFailedException("down", true));

        ChatContextResponse response = chatContextService.buildContext(10L, request());

        assertEquals(RetrievalStatus.UNAVAILABLE, response.retrievalStatus());
        assertEquals(recentMessages, response.recentMessages());
        assertEquals("", response.contextText());
        verifyNoInteractions(chatChunkSearcher);
    }

    /** 예산을 넘겨 묶음이 빠지면 truncated=true다. */
    @Test
    void marksTruncatedWhenBudgetExceeded() {
        givenSnapshot();
        when(embeddingClient.embedQuery("질문")).thenReturn(QUERY_VECTOR);
        String half = "가".repeat(ChatContextTextBuilder.MAX_CONTEXT_TEXT_LENGTH / 2);
        List<ChatContextChunk> chunks = List.of(
                ChatContextChunk.builder().chunkId("1").startMessageId("1").endMessageId("20").content(half).score(0.9).build(),
                ChatContextChunk.builder().chunkId("2").startMessageId("21").endMessageId("40").content(half).score(0.8).build());
        when(chatChunkSearcher.search(any(), any(), any(), any(Integer.class), any())).thenReturn(chunks);

        ChatContextResponse response = chatContextService.buildContext(10L, request());

        assertTrue(response.truncated());
        assertEquals(1, response.relatedChunks().size());
    }

    /** Reader의 404 예외를 바꾸지 않고 그대로 전달하며, 임베딩 서버를 부르지 않는다. */
    @Test
    void propagatesReaderException() {
        when(chatContextReader.read(10L, 1L, 100L)).thenThrow(new ChatRoomNotFoundException());

        assertThrows(ChatRoomNotFoundException.class, () -> chatContextService.buildContext(10L, request()));
        verifyNoInteractions(embeddingClient);
    }

    /** 검색 결과 수는 요청의 topK를 따른다. */
    @Test
    void passesRequestedTopK() {
        givenSnapshot();
        when(embeddingClient.embedQuery("질문")).thenReturn(QUERY_VECTOR);
        when(chatChunkSearcher.search(any(), any(), any(), any(Integer.class), any())).thenReturn(List.of());

        chatContextService.buildContext(10L, new ChatContextRequest("1", "100", "질문", 3));

        verify(chatChunkSearcher).search(10L, 100L, QUERY_VECTOR, 3, Set.of("98"));
    }

    /** 임베딩 서버를 부르는 곳이라 buildContext와 클래스에 트랜잭션이 없어야 한다. */
    @Test
    void buildContextHasNoTransaction() throws NoSuchMethodException {
        assertNull(ChatContextService.class.getAnnotation(Transactional.class));
        assertNull(ChatContextService.class
                .getMethod("buildContext", Long.class, ChatContextRequest.class)
                .getAnnotation(Transactional.class));
    }

    // 접근 확인을 통과한 Reader 결과를 정한다.
    private void givenSnapshot() {
        when(chatContextReader.read(10L, 1L, 100L)).thenReturn(new ChatContextSnapshot("10", "20", recentMessages));
    }

    // 기본 요청(topK 생략 → 5)을 만든다.
    private ChatContextRequest request() {
        return new ChatContextRequest("1", "100", "질문", null);
    }
}
