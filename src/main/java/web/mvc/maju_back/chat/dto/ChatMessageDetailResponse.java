package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;

import java.time.Instant;
import java.util.List;

public record ChatMessageDetailResponse(String messageId, String chatRoomId, String senderType, String messageType,
                                        String content, Long imageId, boolean sent, boolean feedbackApplied,
                                        String selectedCandidateId, Instant createdAt,
                                        List<ChatCandidateResponse> candidates) {
    /** selected가 있으면 content와 selectedCandidateId에 선택한 후보를 반영합니다. 원본 메시지는 바꾸지 않습니다. */
    public static ChatMessageDetailResponse from(
            ChatMessage message, ChatSelectedContentRow selected, List<ChatCandidateResponse> candidates) {
        return new ChatMessageDetailResponse(
                String.valueOf(message.getId()),
                String.valueOf(message.getChatRoom().getId()),
                message.getSenderType(),
                message.getMessageType(),
                selected == null ? message.getContent() : selected.getContent(),
                message.getImage() == null ? null : message.getImage().getId(),
                message.isStatus(),
                message.isCurrent(),
                selected == null ? null : String.valueOf(selected.getCandidateId()),
                message.getCreatedAt(),
                candidates);
    }
}
