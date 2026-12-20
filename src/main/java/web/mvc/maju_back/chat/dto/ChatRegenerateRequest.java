package web.mvc.maju_back.chat.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** A-13 요청 본문입니다. candidateCount를 생략하면 1개를 만듭니다. */
public record ChatRegenerateRequest(@Min(1) @Max(3) Integer candidateCount) {

    public static final int DEFAULT_CANDIDATE_COUNT = 1;

    public ChatRegenerateRequest {
        if (candidateCount == null) {
            candidateCount = DEFAULT_CANDIDATE_COUNT;
        }
    }
}
