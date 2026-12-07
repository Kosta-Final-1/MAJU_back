package web.mvc.maju_back.member.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import org.hibernate.validator.constraints.CodePointLength;

import tools.jackson.databind.JsonNode;
import web.mvc.maju_back.member.domain.MemberInputRules;

public record MemberUpdateRequest(
        @CodePointLength(min = MemberInputRules.MIN_NICKNAME_LENGTH, max = MemberInputRules.MAX_NICKNAME_LENGTH)
        String nickname,
        String timezone
) {

    /** 수정할 필드만 받아 검증하고, 생략한 필드는 null로 전달합니다. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static MemberUpdateRequest from(JsonNode body) {
        if (body == null || !body.isObject() || body.isEmpty()) {
            throw new IllegalArgumentException("At least one profile field is required");
        }

        int supportedFields = (body.has("nickname") ? 1 : 0) + (body.has("timezone") ? 1 : 0);
        if (body.size() != supportedFields) {
            throw new IllegalArgumentException("Unsupported profile field");
        }

        String nickname = readText(body, "nickname");
        String timezone = readText(body, "timezone");
        if (timezone != null && !MemberInputRules.supportsTimezone(timezone)) {
            throw new IllegalArgumentException("Unsupported timezone");
        }

        return new MemberUpdateRequest(nickname, timezone);
    }

    /** 생략한 필드와 명시했지만 유효하지 않은 필드를 구분합니다. */
    private static String readText(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null) {
            return null;
        }
        if (!value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Profile field must be a non-blank string");
        }
        return value.asText();
    }
}
