package web.mvc.maju_back.chat.exception;

import lombok.Getter;

/** 임베딩 서버 호출이 실패했거나 응답이 계약과 다를 때 던집니다. */
@Getter
public class EmbeddingFailedException extends RuntimeException {

    // 잠시 뒤 다시 시도하면 성공할 수 있는 실패인지(서버 장애·시간 초과) 여부
    private final boolean retryable;

    /** 실패 이유와 재시도 가능 여부를 받습니다. */
    public EmbeddingFailedException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    /** 원인 예외까지 함께 받습니다. */
    public EmbeddingFailedException(String message, boolean retryable, Throwable cause) {
        super(message, cause);
        this.retryable = retryable;
    }
}
