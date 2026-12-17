package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatMessage;

import java.time.Instant;

// 목록에 보여 줄 방의 마지막 메시지. imageId는 없으면 null, sent는 정상 전송 여부, feedbackApplied는 is_current 값
// selectedCandidateId는 후보 선택 기능이 생기면 추가 예정
public record ChatLastMessageResponse(String messageId, String chatRoomId, String senderType, String messageType,
                                      String content, String imageId, boolean sent, boolean feedbackApplied,
                                      Instant createdAt) {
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