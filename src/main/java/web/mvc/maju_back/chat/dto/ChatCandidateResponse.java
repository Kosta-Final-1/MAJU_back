package web.mvc.maju_back.chat.dto;

import java.time.Instant;

public record ChatCandidateResponse(String candidateId, String originalMessageId, String content,
                                    String reflectionReason, Instant createdAt) {

}
