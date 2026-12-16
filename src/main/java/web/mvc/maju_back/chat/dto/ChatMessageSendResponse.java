package web.mvc.maju_back.chat.dto;

public record ChatMessageSendResponse(ChatLastMessageResponse userMessage, ChatLastMessageResponse assistantMessage) {
}
