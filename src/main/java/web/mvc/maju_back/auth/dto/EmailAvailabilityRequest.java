package web.mvc.maju_back.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import web.mvc.maju_back.member.domain.MemberInputRules;

public record EmailAvailabilityRequest(@NotBlank @Email @Size(max = 255) String email) {

    public EmailAvailabilityRequest {
        email = MemberInputRules.normalizeEmail(email);
    }
}
