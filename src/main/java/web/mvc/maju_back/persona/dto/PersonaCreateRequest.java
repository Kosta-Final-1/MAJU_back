package web.mvc.maju_back.persona.dto;

import org.hibernate.validator.constraints.CodePointLength;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record PersonaCreateRequest(
        @NotNull
        Long categoryId,

        @NotBlank
        @CodePointLength(max = NAME_MAX_LENGTH)
        String name,

        @NotBlank
        @CodePointLength(max = USER_CALL_NAME_MAX_LENGTH)
        String userCallName,

        @CodePointLength(max = PERSONALITY_DESCRIPTION_MAX_LENGTH)
        String personalityDescription,

        @CodePointLength(max = SPEECH_STYLE_MAX_LENGTH)
        String speechStyle,

        @CodePointLength(max = BACKGROUND_RULES_MAX_LENGTH)
        String backgroundRules
) {

    public static final int NAME_MAX_LENGTH = 30;
    public static final int USER_CALL_NAME_MAX_LENGTH = 30;
    public static final int PERSONALITY_DESCRIPTION_MAX_LENGTH = 1000;
    public static final int SPEECH_STYLE_MAX_LENGTH = 500;
    public static final int BACKGROUND_RULES_MAX_LENGTH = 1000;
}
