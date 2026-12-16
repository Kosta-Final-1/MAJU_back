package web.mvc.maju_back.member.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.JsonNode;
import web.mvc.maju_back.member.domain.MemberInputRules;

public record MemberPasswordChangeRequest(
        @Pattern(regexp = MemberInputRules.PASSWORD_PATTERN) String currentPassword,
        @Pattern(regexp = MemberInputRules.PASSWORD_PATTERN) String newPassword
) {

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static MemberPasswordChangeRequest from(JsonNode body) {
        if (body == null || !body.isObject() || body.size() != 2
                || !body.path("currentPassword").isTextual() || !body.path("newPassword").isTextual()) {
            throw new IllegalArgumentException("Provide both password fields as strings");
        }
        return new MemberPasswordChangeRequest(
                body.path("currentPassword").asText(),
                body.path("newPassword").asText()
        );
    }
}
