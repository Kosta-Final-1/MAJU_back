package web.mvc.maju_back.chat.dto;

import java.util.List;

// A-02 응답. nextCursor는 다음 페이지 요청에 그대로 넘기는 값이고, 더 없으면 null
public record ChatRoomListResponse(List<ChatRoomSummaryResponse> items, String nextCursor, boolean hasMore) {
}
