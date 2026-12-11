package web.mvc.maju_back.persona.dto;

import org.hibernate.validator.constraints.CodePointLength;

import jakarta.validation.constraints.NotBlank;

/** 생성과 초안 수정에서 같은 작성 폼과 검증 규칙을 사용하기 위한 요청 DTO입니다. */
public record PersonaCreateRequest(
        @NotBlank
        @CodePointLength(max = NAME_MAX_LENGTH)
        String name,

        @NotBlank
        @CodePointLength(max = USER_CALL_NAME_MAX_LENGTH)
        String userCallName,

        // 프론트가 선택값을 콤마로 연결한 관계 문자열입니다.
        @NotBlank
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

    static final int NAME_MAX_LENGTH = 30;
    static final int USER_CALL_NAME_MAX_LENGTH = 30;
    // 설명 설정 최댓 값
    static final int DESCRIPTION_MAX_LENGTH = 1000;
}
