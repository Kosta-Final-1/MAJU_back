package web.mvc.maju_back.chat.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** ChatEmbbed 생성 규칙(벡터 차원·메시지 범위)과 벡터 복사 보호를 확인하는 테스트 */
class ChatEmbbedTest {

    private final ChatRoom chatRoom = mock(ChatRoom.class);

    /** 1024차원 벡터와 올바른 범위로 만들 수 있다. */
    @Test
    void createsWithValidDimensionsAndRange() {
        ChatEmbbed chatEmbbed = build(vector(1024), 1L, 20L);

        assertEquals(1L, chatEmbbed.getStartMessageId());
        assertEquals(20L, chatEmbbed.getEndMessageId());
        assertEquals(1024, chatEmbbed.getEmbedding().length);
    }

    /** 시작과 끝이 같은 한 메시지 범위도 허용한다. */
    @Test
    void allowsSingleMessageRange() {
        ChatEmbbed chatEmbbed = build(vector(1024), 5L, 5L);

        assertEquals(5L, chatEmbbed.getEndMessageId());
    }

    /** 1024차원이 아닌 벡터나 빈 벡터는 거부한다. */
    @Test
    void rejectsWrongDimensions() {
        assertThrows(IllegalArgumentException.class, () -> build(vector(3), 1L, 20L));
        assertThrows(IllegalArgumentException.class, () -> build(null, 1L, 20L));
    }

    /** 0 이하 시작, 끝보다 큰 시작, 빈 값 범위는 거부한다. */
    @ParameterizedTest
    @CsvSource(value = {"0, 20", "-1, 20", "21, 20", "null, 20", "1, null"}, nullValues = "null")
    void rejectsInvalidRange(Long startMessageId, Long endMessageId) {
        assertThrows(IllegalArgumentException.class, () -> build(vector(1024), startMessageId, endMessageId));
    }

    /** 방 없이 만들 수 없다. */
    @Test
    void rejectsMissingChatRoom() {
        assertThrows(IllegalArgumentException.class, () -> ChatEmbbed.builder()
                .embedding(vector(1024)).startMessageId(1L).endMessageId(20L).build());
    }

    /** 넘긴 배열이나 꺼낸 배열을 바꿔도 엔티티 안의 벡터는 바뀌지 않는다. */
    @Test
    void protectsEmbeddingFromOutsideChanges() {
        float[] source = vector(1024);
        ChatEmbbed chatEmbbed = build(source, 1L, 20L);

        source[0] = 9f;
        chatEmbbed.getEmbedding()[1] = 9f;

        assertEquals(0.1f, chatEmbbed.getEmbedding()[0]);
        assertEquals(0.1f, chatEmbbed.getEmbedding()[1]);
    }

    // 테스트용 묶음 벡터를 만든다.
    private ChatEmbbed build(float[] embedding, Long startMessageId, Long endMessageId) {
        return ChatEmbbed.builder()
                .chatRoom(chatRoom)
                .embedding(embedding)
                .startMessageId(startMessageId)
                .endMessageId(endMessageId)
                .build();
    }

    // 모든 값이 0.1인 벡터를 만든다.
    private float[] vector(int dimensions) {
        float[] vector = new float[dimensions];
        Arrays.fill(vector, 0.1f);
        return vector;
    }
}
