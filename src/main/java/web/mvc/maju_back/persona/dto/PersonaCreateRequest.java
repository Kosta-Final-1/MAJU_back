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
        String backgroundRules,

        // 말투를 가져온 카톡 분석 번호. 안 보내면(null) 이미 연결된 분석을 그대로 둔다
        Long analysisJobId
) {
    /** 카톡 분석을 새로 연결하지 않을 때 씁니다. */
    public PersonaCreateRequest(
            String name,
            String userCallName,
            String relationshipDescription,
            String personalityDescription,
            String speechStyle,
            String backgroundRules
    ) {
        this(name, userCallName, relationshipDescription, personalityDescription, speechStyle, backgroundRules, null);
    }

    static final int NAME_MAX_LENGTH = 30;
    static final int USER_CALL_NAME_MAX_LENGTH = 30;
    // 설명 설정 최댓 값. 예시 대화 의견 반영(PersonaPreviewService)도 같은 한도로 검사한다
    public static final int DESCRIPTION_MAX_LENGTH = 1000;
}
