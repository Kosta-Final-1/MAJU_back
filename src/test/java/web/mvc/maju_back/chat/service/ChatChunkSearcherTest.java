package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.dto.ChatContextChunk;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;
import web.mvc.maju_back.chat.repository.ChatEmbbedSearchRow;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;

/** ChatChunkSearcher의 검색 조건·앞뒤 확장·중복 제거·topK 규칙과 트랜잭션 위치를 확인하는 테스트 */
class ChatChunkSearcherTest {

    private static final Long ROOM_ID = 10L;
    private static final Long QUESTION_ID = 500L;
    private static final float[] QUERY = {0.5f, -1.0f};

    private final ChatEmbbedRepository chatEmbbedRepository = mock(ChatEmbbedRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatChunkSearcher searcher = new ChatChunkSearcher(
            chatEmbbedRepository, chatMessageRepository, new ChatSelectedContentResolver(chatMessageRepository));

    /** 앞뒤 메시지는 기본적으로 없다. 필요한 테스트에서 따로 정한다. */
    @BeforeEach
    void setUp() {
        when(chatMessageRepository.findRecentMessages(eq(ROOM_ID), anyLong(), any(), any())).thenReturn(List.of());
        when(chatMessageRepository.findChunkCandidates(eq(ROOM_ID), anyLong(), any(), any())).thenReturn(List.of());
    }

    /** 질문 이전 묶음을 topK+2개 찾고, 질문 벡터를 pgvector 문자열로 넘긴다. */
    @Test
    void searchesWithMarginAndVectorLiteral() {
        when(chatEmbbedRepository.searchNearest(anyLong(), anyLong(), anyString(), anyInt())).thenReturn(List.of());

        searcher.search(ROOM_ID, QUESTION_ID, QUERY, 5, Set.of());

        verify(chatEmbbedRepository).searchNearest(ROOM_ID, QUESTION_ID, "[0.5,-1.0]", 7);
    }

    /** 묶음 범위 원문을 "발신자: 내용"으로 만들고 저장 범위·점수·번호를 문자열로 담는다. */
    @Test
    void buildsChunkFromRangeMessages() {
        givenRows(row(7, 101L, 104L, 0.83));
        givenRange(101L, 104L, conversation(101L, 104L));

        List<ChatContextChunk> chunks = searcher.search(ROOM_ID, QUESTION_ID, QUERY, 5, Set.of());

        assertEquals(1, chunks.size());
        ChatContextChunk chunk = chunks.getFirst();
        assertEquals("7", chunk.chunkId());
        assertEquals("101", chunk.startMessageId());
        assertEquals("104", chunk.endMessageId());
        assertEquals(0.83, chunk.score());
        assertEquals("USER: 질문 101\nPERSONA: 답변 102\nUSER: 질문 103\nPERSONA: 답변 104", chunk.content());
    }

    /** 보낸 시각이 있으면 한국 날짜가 바뀔 때만 날짜 줄을 넣는다. */
    @Test
    void addsDateLineWhenKoreanDateChanges() {
        givenRows(row(7, 101L, 103L, 0.8));
        List<ChatMessage> messages = conversation(101L, 103L);
        when(messages.get(0).getCreatedAt()).thenReturn(Instant.parse("2026-12-23T14:00:00Z"));
        when(messages.get(1).getCreatedAt()).thenReturn(Instant.parse("2026-12-23T14:01:00Z"));
        when(messages.get(2).getCreatedAt()).thenReturn(Instant.parse("2026-12-23T15:00:00Z"));
        givenRange(101L, 103L, messages);

        String content = searcher.search(ROOM_ID, QUESTION_ID, QUERY, 5, Set.of()).getFirst().content();

        assertEquals("[2026년 12월 23일 수요일]\nUSER: 질문 101\nPERSONA: 답변 102\n"
                + "[2026년 12월 24일 목요일]\nUSER: 질문 103", content);
    }

    /** 앞뒤로 2개씩 붙이고, 앞 메시지는 오래된 순서로 바꾼다. */
    @Test
    void addsTwoNeighborsOnEachSide() {
        givenRows(row(7, 101L, 104L, 0.8));
        givenRange(101L, 104L, conversation(101L, 104L));
        List<ChatMessage> previousNewestFirst = List.of(message(100L, "PERSONA"), message(99L, "USER"));
        when(chatMessageRepository.findRecentMessages(ROOM_ID, 101L, ChatContextReader.RECENT_SENDER_TYPES,
                PageRequest.of(0, 2))).thenReturn(previousNewestFirst);
        List<ChatMessage> next = List.of(message(105L, "USER"), message(106L, "PERSONA"));
        when(chatMessageRepository.findChunkCandidates(ROOM_ID, 104L, ChatContextReader.RECENT_SENDER_TYPES,
                PageRequest.of(0, 2))).thenReturn(next);

        String content = searcher.search(ROOM_ID, QUESTION_ID, QUERY, 5, Set.of()).getFirst().content();

        assertTrue(content.startsWith("USER: 질문 99\nPERSONA: 답변 100\nUSER: 질문 101"));
        assertTrue(content.endsWith("PERSONA: 답변 104\nUSER: 질문 105\nPERSONA: 답변 106"));
    }

    /** 뒤쪽 이웃에 현재 질문이나 그 이후 메시지가 오면 넣지 않는다. */
    @Test
    void excludesNeighborsFromCurrentQuestion() {
        givenRows(row(7, 101L, 104L, 0.8));
        givenRange(101L, 104L, conversation(101L, 104L));
        List<ChatMessage> next = List.of(message(QUESTION_ID, "USER"));
        when(chatMessageRepository.findChunkCandidates(eq(ROOM_ID), eq(104L), any(), any())).thenReturn(next);

        String content = searcher.search(ROOM_ID, QUESTION_ID, QUERY, 5, Set.of()).getFirst().content();

        assertTrue(content.endsWith("PERSONA: 답변 104"));
    }

    /** 범위 메시지가 모두 최근 대화에 있으면 그 묶음을 빼고, 일부만 겹치면 겹친 메시지만 뺀다. */
    @Test
    void removesMessagesAlreadyInRecentConversation() {
        givenRows(row(7, 101L, 104L, 0.9), row(8, 201L, 204L, 0.8));
        givenRange(101L, 104L, conversation(101L, 104L));
        givenRange(201L, 204L, conversation(201L, 204L));

        List<ChatContextChunk> chunks = searcher.search(
                ROOM_ID, QUESTION_ID, QUERY, 5, Set.of("101", "102", "103", "104", "201", "202"));

        assertEquals(1, chunks.size());
        assertEquals("8", chunks.getFirst().chunkId());
        assertEquals("USER: 질문 203\nPERSONA: 답변 204", chunks.getFirst().content());
    }

    /** 앞 묶음에 이미 들어간 메시지는 뒤 묶음에 다시 넣지 않는다. */
    @Test
    void doesNotRepeatMessagesAcrossChunks() {
        givenRows(row(7, 101L, 104L, 0.9), row(8, 105L, 108L, 0.8));
        givenRange(101L, 104L, conversation(101L, 104L));
        givenRange(105L, 108L, conversation(105L, 108L));
        // 첫 묶음의 뒤쪽 이웃(105·106)이 두 번째 묶음과 겹친다.
        List<ChatMessage> next = List.of(message(105L, "USER"), message(106L, "PERSONA"));
        when(chatMessageRepository.findChunkCandidates(eq(ROOM_ID), eq(104L), any(), any())).thenReturn(next);

        List<ChatContextChunk> chunks = searcher.search(ROOM_ID, QUESTION_ID, QUERY, 5, Set.of());

        assertEquals(2, chunks.size());
        assertEquals("USER: 질문 107\nPERSONA: 답변 108", chunks.get(1).content());
    }

    /** 결과는 최대 topK개, 검색 순서(관련도 높은 순) 그대로다. */
    @Test
    void returnsAtMostTopKInScoreOrder() {
        givenRows(row(1, 101L, 102L, 0.9), row(2, 201L, 202L, 0.8), row(3, 301L, 302L, 0.7));
        givenRange(101L, 102L, conversation(101L, 102L));
        givenRange(201L, 202L, conversation(201L, 202L));
        givenRange(301L, 302L, conversation(301L, 302L));

        List<ChatContextChunk> chunks = searcher.search(ROOM_ID, QUESTION_ID, QUERY, 2, Set.of());

        assertEquals(List.of("1", "2"), chunks.stream().map(ChatContextChunk::chunkId).toList());
    }

    /** 검색과 원문 읽기는 읽기 전용 트랜잭션 안에서 한다. */
    @Test
    void searchesInReadOnlyTransaction() throws NoSuchMethodException {
        Transactional transactional = ChatChunkSearcher.class
                .getMethod("search", Long.class, Long.class, float[].class, int.class, Set.class)
                .getAnnotation(Transactional.class);

        assertTrue(transactional != null && transactional.readOnly());
    }

    // 검색 결과를 정한다.
    private void givenRows(ChatEmbbedSearchRow... rows) {
        List<ChatEmbbedSearchRow> result = List.of(rows);
        when(chatEmbbedRepository.searchNearest(anyLong(), anyLong(), anyString(), anyInt())).thenReturn(result);
    }

    // 묶음 범위의 원문을 정한다.
    private void givenRange(Long start, Long end, List<ChatMessage> messages) {
        when(chatMessageRepository.findMessagesInRange(ROOM_ID, start, end, ChatContextReader.RECENT_SENDER_TYPES))
                .thenReturn(messages);
    }

    // 검색 결과 한 줄을 만든다.
    private ChatEmbbedSearchRow row(int id, Long start, Long end, double score) {
        ChatEmbbedSearchRow row = mock(ChatEmbbedSearchRow.class);
        when(row.getId()).thenReturn(id);
        when(row.getStartMessageId()).thenReturn(start);
        when(row.getEndMessageId()).thenReturn(end);
        when(row.getScore()).thenReturn(score);
        return row;
    }

    // start~end 번호의 USER·PERSONA 교대 메시지를 만든다. 홀수 번호가 USER다.
    private List<ChatMessage> conversation(Long start, Long end) {
        List<ChatMessage> messages = new ArrayList<>();
        for (long id = start; id <= end; id++) {
            messages.add(message(id, id % 2 == 1 ? "USER" : "PERSONA"));
        }
        return messages;
    }

    // 번호와 발신자로 메시지를 만든다. 내용은 "질문 번호" 또는 "답변 번호"다.
    private ChatMessage message(Long id, String senderType) {
        ChatMessage message = mock(ChatMessage.class);
        when(message.getId()).thenReturn(id);
        when(message.getSenderType()).thenReturn(senderType);
        when(message.getContent()).thenReturn(("USER".equals(senderType) ? "질문 " : "답변 ") + id);
        return message;
    }
}
