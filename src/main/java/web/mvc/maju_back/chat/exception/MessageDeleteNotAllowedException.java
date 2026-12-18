package web.mvc.maju_back.chat.exception;

public class MessageDeleteNotAllowedException extends RuntimeException {
    public MessageDeleteNotAllowedException(String message) {
        super(message);
    }
}
