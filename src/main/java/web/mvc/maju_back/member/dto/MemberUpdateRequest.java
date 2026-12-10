package web.mvc.maju_back.member.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import org.hibernate.validator.constraints.CodePointLength;

import tools.jackson.databind.JsonNode;
import web.mvc.maju_back.member.domain.MemberInputRules;

public record MemberUpdateRequest(
        @CodePointLength(min = MemberInputRules.MIN_NICKNAME_LENGTH, max = MemberInputRules.MAX_NICKNAME_LENGTH)
        String nickname
) {

    /** 닉네임 한 필드만 받으며 JSON 문자열인지 검증합니다. */
    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static MemberUpdateRequest from(JsonNode body) {
        if (body == null || !body.isObject() || body.size() != 1 || !body.has("nickname")) {
            throw new IllegalArgumentException("Only nickname is accepted");
        }

        JsonNode nickname = body.get("nickname");
        if (!nickname.isTextual() || nickname.asText().isBlank()) {
            throw new IllegalArgumentException("Nickname must be a non-blank string");
        }
        return new MemberUpdateRequest(nickname.asText());
    }
}
