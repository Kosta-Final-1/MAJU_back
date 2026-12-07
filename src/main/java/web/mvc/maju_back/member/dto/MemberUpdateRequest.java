package web.mvc.maju_back.member.dto;

import java.time.ZoneId;

import com.fasterxml.jackson.annotation.JsonCreator;
import org.hibernate.validator.constraints.CodePointLength;

import tools.jackson.databind.JsonNode;

public record MemberUpdateRequest(
        @CodePointLength(min = 4, max = 15) String nickname,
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
        if (timezone != null && !ZoneId.getAvailableZoneIds().contains(timezone)) {
            throw new IllegalArgumentException("Unsupported timezone");
        }

        return new MemberUpdateRequest(nickname, timezone);
    }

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
