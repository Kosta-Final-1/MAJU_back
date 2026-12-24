package web.mvc.maju_back.persona.dto;

import org.hibernate.validator.constraints.CodePointLength;

import jakarta.validation.constraints.Pattern;

/** 설정 화면은 바꾼 항목만 보내서 모든 항목이 선택이다. 글자 수 규칙은 생성할 때와 같다. */
public record PersonaUpdateRequest(
        // 이름·호칭·관계는 꼭 있어야 하는 값이라서, 보냈다면 공백만 있으면 안 된다
        @Pattern(regexp = NOT_BLANK_IF_PRESENT)
        @CodePointLength(max = PersonaCreateRequest.NAME_MAX_LENGTH)
        String name,

        @Pattern(regexp = NOT_BLANK_IF_PRESENT)
        @CodePointLength(max = PersonaCreateRequest.USER_CALL_NAME_MAX_LENGTH)
        String userCallName,

        @Pattern(regexp = NOT_BLANK_IF_PRESENT)
        @CodePointLength(max = PersonaCreateRequest.DESCRIPTION_MAX_LENGTH)
        String relationshipDescription,

        // 성격·말투·배경은 비워 둘 수 있어서 빈 값("")을 보내면 비운다
        @CodePointLength(max = PersonaCreateRequest.DESCRIPTION_MAX_LENGTH)
        String personalityDescription,

        @CodePointLength(max = PersonaCreateRequest.DESCRIPTION_MAX_LENGTH)
        String speechStyle,

        @CodePointLength(max = PersonaCreateRequest.DESCRIPTION_MAX_LENGTH)
        String backgroundRules,

        // 카톡 분석 결과를 반영할 때만 보낸다. 안 보내면(null) 이미 연결된 분석을 그대로 둔다
        Long analysisJobId
) {

    /**
     * 이름·호칭·관계를 빈 값으로 지우지 못하게 막는다. 안 보낸 것(null)은 "안 바꿈"이라 통과시킨다.
     * 일반 공백만 보는 \S 대신 javaWhitespace를 써서, 전각 공백(U+3000)처럼 눈에 안 보이는 공백만 있는 값도 막는다.
     */
    static final String NOT_BLANK_IF_PRESENT = "(?s).*[^\\p{javaWhitespace}].*";
}
