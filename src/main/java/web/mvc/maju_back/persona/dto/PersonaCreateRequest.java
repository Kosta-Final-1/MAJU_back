package web.mvc.maju_back.persona.dto;

import org.hibernate.validator.constraints.CodePointLength;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.AssertTrue;

/** 생성과 초안 수정에서 같은 작성 폼과 검증 규칙을 사용하기 위한 요청 DTO입니다. */
public record PersonaCreateRequest(
        Long categoryId,

        @NotBlank
        @CodePointLength(max = NAME_MAX_LENGTH)
        String name,

        @NotBlank
        @CodePointLength(max = USER_CALL_NAME_MAX_LENGTH)
        String userCallName,

        //관계 설명
        @CodePointLength(max = DESCRIPTION_MAX_LENGTH)
        String relationshipDescription,

        // 성격 설명
        @CodePointLength(max = DESCRIPTION_MAX_LENGTH)
        String personalityDescription,

        // 말투 설명
        @CodePointLength(max = DESCRIPTION_MAX_LENGTH)
        String speechStyle,

        // 배경 설정
        @CodePointLength(max = DESCRIPTION_MAX_LENGTH)
        String backgroundRules
) {

    /** 선택한 카테고리나 직접 작성한 관계 설명 중 하나는 있어야 상세정보의 필수 관계 값을 저장할 수 있습니다. */
    @AssertTrue
    public boolean isRelationshipProvided() {
        return categoryId != null || (relationshipDescription != null && !relationshipDescription.isBlank());
    }

    static final int NAME_MAX_LENGTH = 30;
    static final int USER_CALL_NAME_MAX_LENGTH = 30;
    // 설명 설정 최댓 값
    static final int DESCRIPTION_MAX_LENGTH = 1000;
}
