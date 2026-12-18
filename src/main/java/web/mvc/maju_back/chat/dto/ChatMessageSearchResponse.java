package web.mvc.maju_back.chat.dto;

import java.util.List;

public record ChatMessageSearchResponse(List<ChatMessageSearchItem> items, String nextCursor, boolean hasMore) {
}
