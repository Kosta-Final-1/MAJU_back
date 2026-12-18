package web.mvc.maju_back.chat.dto;

import java.util.List;

// A-12 주변 대화 응답. items는 기준 메시지를 포함해 오래된 메시지부터
public record ChatMessageContextResponse(String anchorMessageId, List<ChatLastMessageResponse> items, boolean hasBefore, boolean hasAfter) {
}
