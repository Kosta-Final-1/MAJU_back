package web.mvc.maju_back.chat.client;

/** 임베딩할 텍스트 한 개와, 응답에서 짝을 찾을 때 쓰는 상관 ID */
public record EmbeddingInput(String inputId, String text) {

    /** 대화 원문이 로그에 남지 않도록 text를 가립니다. */
    @Override
    public String toString() {
        return "EmbeddingInput[inputId=" + inputId + ", text=withheld]";
    }
}
