package web.mvc.maju_back.chat.dto;

public record ChatMessageSendRequest(String clientRequestId, String messageType, String content) {

}
