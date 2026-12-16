package web.mvc.maju_back.chat.exception;

// A-05의 beforeMessageId가 숫자가 아니거나 다른 방의 메시지일 때 던지는 예외 (400)
public class InvalidMessagePositionException extends RuntimeException {
    public InvalidMessagePositionException(String message) {
        super(message);
    }
}
