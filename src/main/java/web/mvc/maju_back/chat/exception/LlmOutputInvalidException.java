package web.mvc.maju_back.chat.exception;

/** AI 호출이 실패했거나 쓸 수 있는 결과가 하나도 없을 때 던집니다. */
public class LlmOutputInvalidException extends RuntimeException {
    public LlmOutputInvalidException(String message) {
        super(message);
    }
}
