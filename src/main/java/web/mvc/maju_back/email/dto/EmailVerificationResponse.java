package web.mvc.maju_back.email.dto;

import java.util.UUID;

public record EmailVerificationResponse(UUID verificationId, long expiresInSeconds, long resendAfterSeconds) {
    @Override
    public String toString() {
        return "EmailVerificationResponse[verificationId withheld]";
    }
}
