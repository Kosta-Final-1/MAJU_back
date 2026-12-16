package web.mvc.maju_back.chat.exception;

public class ChatRoomInactiveException extends RuntimeException {
    public ChatRoomInactiveException(String message) {
        super(message);
    }
}
