package web.mvc.maju_back.chat.exception;

public class InvalidMessageRequestException extends RuntimeException {
    public InvalidMessageRequestException(String message) {
        super(message);
    }
}
