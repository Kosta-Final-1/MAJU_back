package web.mvc.maju_back.email.dto;

import java.util.UUID;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import web.mvc.maju_back.member.domain.MemberInputRules;

public record EmailVerificationConfirmRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull UUID verificationId,
        @NotBlank @Pattern(regexp = "[0-9]{6}") String verificationCode
) {
    public EmailVerificationConfirmRequest {
        email = MemberInputRules.normalizeEmail(email);
    }

    @Override
    public String toString() {
        return "EmailVerificationConfirmRequest[credentials withheld]";
    }
}
