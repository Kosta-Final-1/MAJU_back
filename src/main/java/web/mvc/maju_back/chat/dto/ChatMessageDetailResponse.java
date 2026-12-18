package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatMessage;

import java.time.Instant;
import java.util.List;

public record ChatMessageDetailResponse(String messageId, String chatRoomId, String senderType, String messageType,
                                        String content, Long imageId, boolean sent, boolean feedbackApplied,
                                        Instant createdAt, List<ChatCandidateResponse> candidates) {
    public static ChatMessageDetailResponse from(ChatMessage message, List<ChatCandidateResponse> candidates) {
        return new ChatMessageDetailResponse(
                String.valueOf(message.getId()),
                String.valueOf(message.getChatRoom().getId()),
                message.getSenderType(),
                message.getMessageType(),
                message.getContent(),
                message.getImage() == null ? null : message.getImage().getId(),
                message.isStatus(),
                message.isCurrent(),
                message.getCreatedAt(),
                candidates);
    }
}
