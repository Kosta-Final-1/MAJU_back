package web.mvc.maju_back.auth.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

import web.mvc.maju_back.member.domain.MemberInputRules;

public record LoginRequest(
        @NotBlank @Email @Size(max = 255) String id,
        @NotBlank @Pattern(regexp = MemberInputRules.PASSWORD_PATTERN) String password
) {

    /** 로그인 이메일의 앞뒤 공백을 제거하고 소문자로 통일합니다. */
    public LoginRequest {
        id = MemberInputRules.normalizeEmail(id);
    }

    /** JSON 문자열만 로그인 필드로 받아 숫자 등의 자동 형 변환을 막습니다. */
    @JsonCreator
    public static LoginRequest from(
            @JsonProperty("id") JsonNode id,
            @JsonProperty("password") JsonNode password
    ) {
        return new LoginRequest(textValue(id), textValue(password));
    }

    /** 문자열이 아닌 값은 null로 반환해 필수값 검증에서 거부되도록 합니다. */
    private static String textValue(JsonNode node) {
        return node != null && node.isTextual() ? node.asText() : null;
    }

    /** 로그나 디버깅 출력에 로그인 자격 증명이 포함되지 않도록 합니다. */
    @Override
    public String toString() {
        return "LoginRequest[credentials withheld]";
    }
}
