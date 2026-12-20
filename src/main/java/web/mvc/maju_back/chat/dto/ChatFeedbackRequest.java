package web.mvc.maju_back.chat.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A-15 요청 본문입니다. candidateCount를 생략하면 1개를 만듭니다. */
public record ChatFeedbackRequest(
        @NotBlank @Size(max = 1000) String feedback,
        @Min(1) @Max(3) Integer candidateCount
) {
    public ChatFeedbackRequest {
        if (candidateCount == null) {
            candidateCount = ChatRegenerateRequest.DEFAULT_CANDIDATE_COUNT;
        }
    }
}
