package web.mvc.maju_back.chat.dto;

public record ChatReadResponse(String chatRoomId, String lastReadMessageId, long unreadCount) {
}
