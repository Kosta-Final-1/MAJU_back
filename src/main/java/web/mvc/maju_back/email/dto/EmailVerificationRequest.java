package web.mvc.maju_back.email.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import web.mvc.maju_back.member.domain.MemberInputRules;

public record EmailVerificationRequest(
        @NotBlank @Email @Size(max = 255) String email
) {
    public EmailVerificationRequest {
        email = MemberInputRules.normalizeEmail(email);
    }

    @Override
    public String toString() {
        return "EmailVerificationRequest[credentials withheld]";
    }
}
