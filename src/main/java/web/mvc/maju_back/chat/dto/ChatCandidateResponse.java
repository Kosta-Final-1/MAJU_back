package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatFeedbackCandidate;

import java.time.Instant;

public record ChatCandidateResponse(String candidateId, String originalMessageId, String content,
                                    String reflectionReason, Instant createdAt) {

    public static ChatCandidateResponse from(ChatFeedbackCandidate candidate) {
        return new ChatCandidateResponse(
                String.valueOf(candidate.getId()),
                String.valueOf(candidate.getOriginalMessage().getId()),
                candidate.getContent(),
                candidate.getReason(),
                candidate.getCreatedAt());
    }
}
