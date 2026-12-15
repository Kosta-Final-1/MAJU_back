package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatMessage;

import java.time.Instant;

public record ChatLastMessageResponse(String messageId, String chatRoomId, String senderType, String messageType, String content, String imageId, boolean sent, boolean feedbackApplied, Instant createdAt) {
    public static ChatLastMessageResponse from(ChatMessage message) {
        return new ChatLastMessageResponse(
                String.valueOf(message.getId()),
                String.valueOf(message.getChatRoom().getId()),
                message.getSenderType(),
                message.getMessageType(),
                message.getContent(),
                message.getImage() == null ? null : String.valueOf(message.getImage().getId()),
                message.isStatus(),
                message.isCurrent(),
                message.getCreatedAt());
    }
}