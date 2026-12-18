package web.mvc.maju_back.chat.exception;

public class MessageNotRetryableException extends RuntimeException {
    public MessageNotRetryableException(String message) {
        super(message);
    }
}