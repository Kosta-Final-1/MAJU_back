package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatMessage;

public record ChatMessageSearchItem(String messageId, String content) {
    public static ChatMessageSearchItem from(ChatMessage message) {
        return new ChatMessageSearchItem(String.valueOf(message.getId()), message.getContent());
    }
}
