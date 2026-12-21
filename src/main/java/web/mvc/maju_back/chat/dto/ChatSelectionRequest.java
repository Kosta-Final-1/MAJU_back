package web.mvc.maju_back.chat.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/**
 * A-14 요청 본문입니다. candidateId의 null은 "원본 복원"이라서, 키를 빠뜨린 요청과 구분하려고 JsonNode로 받습니다.
 */
public record ChatSelectionRequest(
        @NotNull JsonNode candidateId,
        @Size(max = 1000) String selectionReason
) {
    @AssertTrue
    public boolean isCandidateIdValid() {
        return candidateId == null || candidateId.isNull()
                || candidateId.isString() && candidateId.stringValue().matches("[1-9][0-9]{0,17}");
    }

    @AssertTrue
    public boolean isSelectionReasonPresent() {
        return candidateId == null || candidateId.isNull() || selectionReason != null && !selectionReason.isBlank();
    }

    /** 원본 복원이면 null입니다. */
    public Long candidateIdValue() {
        return candidateId.isNull() ? null : Long.valueOf(candidateId.stringValue());
    }
}
