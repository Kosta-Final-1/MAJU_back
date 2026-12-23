package web.mvc.maju_back.email.exception;

import java.time.Duration;

public class EmailVerificationException extends RuntimeException {
    public enum Reason {
        VERIFICATION_RATE_LIMITED, INVALID_VERIFICATION_CODE, VERIFICATION_EXPIRED,
        INVALID_VERIFICATION_TOKEN, VERIFICATION_TOKEN_EXPIRED, VERIFICATION_UNAVAILABLE
    }

    private final Reason reason;
    private final Duration retryAfter;

    public EmailVerificationException(Reason reason) {
        this(reason, Duration.ZERO);
    }

    public EmailVerificationException(Reason reason, Duration retryAfter) {
        super(reason.name());
        this.reason = reason;
        this.retryAfter = retryAfter;
    }

    public Reason reason() {
        return reason;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
