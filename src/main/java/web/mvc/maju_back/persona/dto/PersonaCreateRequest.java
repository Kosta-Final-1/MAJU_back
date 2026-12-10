package web.mvc.maju_back.persona.dto;

import org.hibernate.validator.constraints.CodePointLength;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PersonaCreateRequest(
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

    static final int NAME_MAX_LENGTH = 30;
    static final int USER_CALL_NAME_MAX_LENGTH = 30;
    // 설명 설정 최댓 값
    static final int DESCRIPTION_MAX_LENGTH = 1000;
}
