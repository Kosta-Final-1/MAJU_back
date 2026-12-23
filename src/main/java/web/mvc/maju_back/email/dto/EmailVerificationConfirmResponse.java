package web.mvc.maju_back.email.dto;

public record EmailVerificationConfirmResponse(String verificationToken, long expiresInSeconds) {

    @Override
    public String toString() {
        return "EmailVerificationConfirmResponse[credentials withheld]";
    }
}
