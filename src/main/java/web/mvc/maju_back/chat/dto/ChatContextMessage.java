package web.mvc.maju_back.chat.dto;

import java.time.Instant;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatMessageText;

/**
 * M-01 응답의 최근 대화 메시지 한 개입니다.
 * 선택된 후보가 있으면 content만 후보 내용이며, messageId는 원본 ID를 유지합니다.
 * createdAt은 메시지를 보낸 시각이며, 모르면 null입니다.
 * senderType은 USER 또는 PERSONA입니다(SYSTEM은 최근 대화에서 제외).
 */
public record ChatContextMessage(
        String messageId,
        String senderType,
        String content,
        Instant createdAt
) {
    /** 보낸 시각을 모를 때 씁니다. */
    public ChatContextMessage(String messageId, String senderType, String content) {
        this(messageId, senderType, content, null);
    }

    /** 원본 메시지를 응답 형식으로 바꿉니다. 사진 메시지는 사진 이야기를 글로 풀어 씁니다. ID는 JSON 문자열 규칙에 맞춰 문자열로 바꿉니다. */
    public static ChatContextMessage from(ChatMessage message) {
        return new ChatContextMessage(
                String.valueOf(message.getId()),
                message.getSenderType(),
                ChatMessageText.forHistory(message),
                message.getCreatedAt()
        );
    }
}