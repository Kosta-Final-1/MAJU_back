package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import web.mvc.maju_back.chat.dto.ChatContextChunk;
import web.mvc.maju_back.chat.dto.ChatContextText;

/** ChatContextTextBuilder의 예산 적용·관련도 우선·대화 순서 출력 규칙을 확인하는 테스트 */
class ChatContextTextBuilderTest {

    private static final int MAX = ChatContextTextBuilder.MAX_CONTEXT_TEXT_LENGTH;

    private final ChatContextTextBuilder builder = new ChatContextTextBuilder();

    /** 예산 안이면 모두 담고, 텍스트는 오래된 대화부터 이어 붙인다. */
    @Test
    void includesAllWithinBudgetInConversationOrder() {
        ChatContextChunk newer = chunk("2", 50L, "USER: 최근 이야기", 0.9);
        ChatContextChunk older = chunk("1", 10L, "USER: 옛날 이야기", 0.8);

        ChatContextText result = builder.build(List.of(newer, older));

        assertEquals(List.of(newer, older), result.includedChunks());
        assertEquals("[과거 대화]\nUSER: 옛날 이야기\n\n[과거 대화]\nUSER: 최근 이야기", result.text());
        assertFalse(result.truncated());
    }

    /** 예산을 넘으면 관련도 낮은 묶음을 빼고 truncated=true로 표시한다. */
    @Test
    void dropsLowerScoreChunksOverBudget() {
        ChatContextChunk best = chunk("1", 10L, "가".repeat(MAX / 2), 0.9);
        ChatContextChunk second = chunk("2", 50L, "나".repeat(MAX / 2), 0.8);
        ChatContextChunk small = chunk("3", 90L, "다".repeat(10), 0.7);

        ChatContextText result = builder.build(List.of(best, second, small));

        assertEquals(List.of(best, small), result.includedChunks());
        assertTrue(result.truncated());
        assertTrue(result.text().length() <= MAX);
    }

    /** 가장 관련 높은 묶음 하나만으로 예산을 넘으면 그 내용을 예산에 맞게 자른다. */
    @Test
    void cutsSingleChunkLongerThanBudget() {
        ChatContextChunk huge = chunk("1", 10L, "가".repeat(MAX * 2), 0.9);

        ChatContextText result = builder.build(List.of(huge));

        assertEquals(1, result.includedChunks().size());
        assertEquals(MAX, result.text().length());
        assertTrue(result.truncated());
    }

    /** 묶음이 없으면 빈 텍스트다. */
    @Test
    void buildsEmptyTextWithoutChunks() {
        ChatContextText result = builder.build(List.of());

        assertEquals("", result.text());
        assertFalse(result.truncated());
    }

    // 테스트용 묶음을 만든다.
    private ChatContextChunk chunk(String id, Long start, String content, double score) {
        return ChatContextChunk.builder()
                .chunkId(id)
                .startMessageId(String.valueOf(start))
                .endMessageId(String.valueOf(start + 19))
                .content(content)
                .score(score)
                .build();
    }
}
