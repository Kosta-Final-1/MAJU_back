package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;

import java.time.Instant;

// 목록에 보여 줄 방의 마지막 메시지. imageId는 없으면 null, sent는 정상 전송 여부, feedbackApplied는 is_current 값
// selectedCandidateId는 선택한 후보의 번호이며 원본을 쓰면 null. 후보를 선택했으면 content도 후보 내용
public record ChatLastMessageResponse(String messageId, String chatRoomId, String senderType, String messageType,
                                      String content, Long imageId, boolean sent, boolean feedbackApplied,
                                      String selectedCandidateId, Instant createdAt) {
    public static ChatLastMessageResponse from(ChatMessage message) {
        return from(message, null);
    }

    /** selected가 있으면 content와 selectedCandidateId에 선택한 후보를 반영합니다. 원본 메시지는 바꾸지 않습니다. */
    public static ChatLastMessageResponse from(ChatMessage message, ChatSelectedContentRow selected) {
        return new ChatLastMessageResponse(
                String.valueOf(message.getId()),
                String.valueOf(message.getChatRoom().getId()),
                message.getSenderType(),
                message.getMessageType(),
                selected == null ? message.getContent() : selected.getContent(),
                message.getImage() == null ? null : message.getImage().getId(),
                message.isStatus(),
                message.isCurrent(),
                selected == null ? null : String.valueOf(selected.getCandidateId()),
                message.getCreatedAt());
    }
}
