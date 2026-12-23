package web.mvc.maju_back.email.dto;

public record EmailVerificationResponse(long expiresInSeconds, long resendAfterSeconds) {}
