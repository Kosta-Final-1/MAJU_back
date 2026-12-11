package web.mvc.maju_back.member.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.CodePointLength;

import tools.jackson.databind.JsonNode;
import web.mvc.maju_back.member.domain.MemberInputRules;

public record MemberUpdateRequest(
        @CodePointLength(min = MemberInputRules.MIN_NICKNAME_LENGTH, max = MemberInputRules.MAX_NICKNAME_LENGTH)
        String nickname,
        @Pattern(regexp = MemberInputRules.PASSWORD_PATTERN) String currentPassword,
        @Pattern(regexp = MemberInputRules.PASSWORD_PATTERN) String newPassword
) {

    /** 닉네임과 비밀번호 변경에 사용할 필드를 검증합니다. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static MemberUpdateRequest from(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw new IllegalArgumentException("Profile update must be a JSON object");
        }

        String nickname = readOptionalText(body, "nickname");
        String currentPassword = readOptionalText(body, "currentPassword");
        String newPassword = readOptionalText(body, "newPassword");
        if ((currentPassword == null) != (newPassword == null)) {
            throw new IllegalArgumentException("Provide both password fields");
        }
        int supportedFields = (nickname == null ? 0 : 1) + (newPassword == null ? 0 : 2);
        if (supportedFields == 0 || body.size() != supportedFields) {
            throw new IllegalArgumentException("Provide a nickname or both password fields");
        }
        return new MemberUpdateRequest(nickname, currentPassword, newPassword);
    }

    private static String readOptionalText(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null) {
            return null;
        }
        if (!value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Profile fields must be non-blank strings");
        }
        return value.asText();
    }
}
