package web.mvc.maju_back.chat.dto;

import java.util.List;

public record ChatCandidateListResponse(String originalMessageId, List<ChatCandidateResponse> candidates) {
}
