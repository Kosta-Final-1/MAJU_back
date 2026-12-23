package web.mvc.maju_back.email.policy;

import java.time.Duration;

public final class EmailVerificationPolicy {
    public static final Duration CODE_TTL = Duration.ofMinutes(5);
    public static final Duration COOLDOWN = Duration.ofSeconds(60);
    public static final Duration TOKEN_TTL = Duration.ofMinutes(30);
    public static final int MAX_FAILURES = 5;
    public static final Duration REQUEST_WINDOW = Duration.ofHours(1);
    public static final int REQUESTS_PER_IP = 30;
    public static final int ISSUES_PER_IP_EMAIL = 5;
    public static final int ISSUES_PER_EMAIL = 10;

    private EmailVerificationPolicy() {}
}
