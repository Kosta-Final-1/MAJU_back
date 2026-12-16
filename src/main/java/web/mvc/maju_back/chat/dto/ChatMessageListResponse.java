package web.mvc.maju_back.chat.dto;

import java.util.List;

// A-05 대화 내역 응답. items는 오래된 메시지부터, nextCursor는 이번 페이지에서 가장 오래된 메시지 번호(더 없으면 null)
public record ChatMessageListResponse(List<ChatLastMessageResponse> items, String nextCursor, boolean hasMore) {
}
