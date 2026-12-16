package web.mvc.maju_back.chat.client;

/** P-01 응답의 inputId와 그 텍스트의 벡터 */
public record EmbeddingVector(String inputId, float[] embedding) {

    /** 1024개 숫자 대신 차원 수만 보여 로그가 길어지지 않게 합니다. */
    @Override
    public String toString() {
        int dimensions = embedding == null ? 0 : embedding.length;
        return "EmbeddingVector[inputId=" + inputId + ", dimensions=" + dimensions + "]";
    }
}
