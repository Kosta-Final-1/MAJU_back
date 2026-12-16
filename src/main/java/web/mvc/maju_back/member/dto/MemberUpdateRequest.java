package web.mvc.maju_back.member.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import org.hibernate.validator.constraints.CodePointLength;

import tools.jackson.databind.JsonNode;
import web.mvc.maju_back.member.domain.MemberInputRules;

public record MemberUpdateRequest(
        @CodePointLength(min = MemberInputRules.MIN_NICKNAME_LENGTH, max = MemberInputRules.MAX_NICKNAME_LENGTH)
        String nickname
) {

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static MemberUpdateRequest from(JsonNode body) {
        if (body == null || !body.isObject() || body.size() != 1
                || !body.path("nickname").isTextual() || body.path("nickname").asText().isBlank()) {
            throw new IllegalArgumentException("Provide a non-blank nickname");
        }
        return new MemberUpdateRequest(body.path("nickname").asText());
    }
}
