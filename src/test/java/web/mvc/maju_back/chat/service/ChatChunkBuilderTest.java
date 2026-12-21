package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import web.mvc.maju_back.chat.dto.ChatChunk;
import web.mvc.maju_back.chat.dto.ChatChunkMessage;

/** ChatChunkBuilder의 20개 기준·턴 경계·겹침 없음·미완료 턴 제외 규칙을 확인하는 테스트 */
class ChatChunkBuilderTest {

    private final ChatChunkBuilder builder = new ChatChunkBuilder();

    /** 완료된 메시지가 정확히 20개면 묶음 하나를 만든다. */
    @Test
    void buildsOneChunkFromTwentyCompletedMessages() {
        List<ChatChunk> chunks = builder.build(conversation(10, 1));

        assertEquals(1, chunks.size());
        assertEquals(1L, chunks.getFirst().startMessageId());
        assertEquals(20L, chunks.getFirst().endMessageId());
        assertEquals(20, chunks.getFirst().messageCount());
    }

    /** 20개가 안 되면 묶지 않고 다음 실행으로 넘긴다. */
    @Test
    void leavesFewerThanTwentyMessagesUnchunked() {
        assertTrue(builder.build(conversation(9, 1)).isEmpty());
        assertTrue(builder.build(List.of()).isEmpty());
    }

    /** 턴 중간에서 자르지 않으므로 마지막 턴까지 넣어 20개를 조금 넘길 수 있다. */
    @Test
    void doesNotCutInsideTurn() {
        List<ChatChunkMessage> messages = new ArrayList<>(conversation(9, 1));
        messages.add(user(19));
        messages.add(persona(20));
        messages.add(persona(21));

        List<ChatChunk> chunks = builder.build(messages);

        assertEquals(1, chunks.size());
        assertEquals(21L, chunks.getFirst().endMessageId());
        assertEquals(21, chunks.getFirst().messageCount());
    }

    /** 40개면 겹치지 않는 묶음 두 개를 만든다. */
    @Test
    void buildsNonOverlappingChunks() {
        List<ChatChunk> chunks = builder.build(conversation(20, 1));

        assertEquals(2, chunks.size());
        assertEquals(20L, chunks.get(0).endMessageId());
        assertEquals(21L, chunks.get(1).startMessageId());
        assertEquals(40L, chunks.get(1).endMessageId());
    }

    /** PERSONA 응답이 아직 없는 마지막 USER 질문은 묶음에 넣지 않는다. */
    @Test
    void excludesTrailingQuestionWithoutReply() {
        List<ChatChunkMessage> messages = new ArrayList<>(conversation(10, 1));
        messages.add(user(21));

        List<ChatChunk> chunks = builder.build(messages);

        assertEquals(1, chunks.size());
        assertEquals(20L, chunks.getFirst().endMessageId());
    }

    /** 마지막 질문이 빠져 20개가 안 되면 묶음을 만들지 않는다. */
    @Test
    void doesNotCountTrailingQuestionTowardChunkSize() {
        List<ChatChunkMessage> messages = new ArrayList<>(conversation(9, 1));
        messages.add(persona(19));
        messages.add(user(20));

        assertTrue(builder.build(messages).isEmpty());
    }

    /** 묶음 텍스트는 "발신자: 내용" 줄을 오래된 순서로 이어 붙인다. */
    @Test
    void writesSenderAndContentLines() {
        ChatChunk chunk = builder.build(conversation(10, 1)).getFirst();

        assertTrue(chunk.text().startsWith("USER: 질문 1\nPERSONA: 답변 2\nUSER: 질문 3"));
        assertTrue(chunk.text().endsWith("PERSONA: 답변 20"));
    }

    /** 닫힌 빈 구간은 20개 미만이어도 한 묶음으로 만든다. */
    @Test
    void buildsShortClosedRange() {
        List<ChatChunk> chunks = builder.buildClosed(conversation(9, 21));

        assertEquals(1, chunks.size());
        assertEquals(21L, chunks.getFirst().startMessageId());
        assertEquals(38L, chunks.getFirst().endMessageId());
    }

    /** 닫힌 빈 구간은 20개 단위로 자른 뒤 남는 끝부분도, 응답 없는 마지막 질문까지 묶는다. */
    @Test
    void includesRemainderAndUnansweredQuestionInClosedRange() {
        List<ChatChunkMessage> messages = new ArrayList<>(conversation(11, 1));
        messages.add(user(23));

        List<ChatChunk> chunks = builder.buildClosed(messages);

        assertEquals(2, chunks.size());
        assertEquals(20L, chunks.get(0).endMessageId());
        assertEquals(21L, chunks.get(1).startMessageId());
        assertEquals(23L, chunks.get(1).endMessageId());
    }

    /** 닫힌 빈 구간이 비어 있으면 묶음이 없다. */
    @Test
    void buildsNothingFromEmptyClosedRange() {
        assertTrue(builder.buildClosed(List.of()).isEmpty());
    }

    /** USER·PERSONA가 아닌 메시지가 섞이면 거부한다. */
    @Test
    void rejectsOtherSenderTypes() {
        List<ChatChunkMessage> messages = List.of(user(1), new ChatChunkMessage(2L, "SYSTEM", "안내"));

        assertThrows(IllegalArgumentException.class, () -> builder.build(messages));
    }

    /** 메시지 ID가 오름차순이 아니면 거부한다. */
    @Test
    void rejectsMessagesNotInAscendingOrder() {
        List<ChatChunkMessage> messages = List.of(user(2), persona(1));

        assertThrows(IllegalArgumentException.class, () -> builder.build(messages));
    }

    /** 대화 원문이 로그에 남지 않도록 toString에서 가린다. */
    @Test
    void hidesTextInToString() {
        ChatChunk chunk = builder.build(conversation(10, 1)).getFirst();

        assertTrue(chunk.toString().contains("text=withheld"));
        assertTrue(user(1).toString().contains("content=withheld"));
    }

    // USER 질문과 PERSONA 답변이 번갈아 오는 완료된 대화를 turns개 만든다. ID는 firstId부터 1씩 늘어난다.
    private List<ChatChunkMessage> conversation(int turns, long firstId) {
        List<ChatChunkMessage> messages = new ArrayList<>();
        long id = firstId;
        for (int i = 0; i < turns; i++) {
            messages.add(user(id++));
            messages.add(persona(id++));
        }
        return messages;
    }

    // USER 질문 메시지를 만든다.
    private ChatChunkMessage user(long id) {
        return new ChatChunkMessage(id, "USER", "질문 " + id);
    }

    // PERSONA 답변 메시지를 만든다.
    private ChatChunkMessage persona(long id) {
        return new ChatChunkMessage(id, "PERSONA", "답변 " + id);
    }
}
