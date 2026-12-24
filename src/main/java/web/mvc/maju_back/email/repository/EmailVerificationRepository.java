package web.mvc.maju_back.email.repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;
import org.springframework.util.Assert;
import web.mvc.maju_back.member.domain.MemberInputRules;

import static web.mvc.maju_back.email.policy.EmailVerificationPolicy.*;

@Repository
public class EmailVerificationRepository {

    public enum Confirmation { VERIFIED, INVALID, EXPIRED }
    public enum Consumption { CONSUMED, MISMATCH, MISSING }

    private static final RedisScript<Long> ISSUE = script("issue");
    private static final RedisScript<Long> REQUEST_LIMIT = script("request-limit");
    private static final RedisScript<Long> CANCEL = script("cancel");
    private static final RedisScript<Long> CONFIRM = script("confirm");
    private static final RedisScript<Long> CONSUME = script("consume");

    private final StringRedisTemplate redis;
    private final String prefix;

    @Autowired
    public EmailVerificationRepository(StringRedisTemplate redis) {
        this(redis, "email:signup:");
    }

    private EmailVerificationRepository(StringRedisTemplate redis, String prefix) {
        this.redis = redis;
        this.prefix = prefix;
    }

    public static EmailVerificationRepository passwordReset(StringRedisTemplate redis) {
        return new EmailVerificationRepository(redis, "email:password-reset:");
    }

    public void discardResetCode(String email, UUID issueId) {
        // 검증값만 지워 미가입 주소와 같은 실패 횟수, 만료, 재발급 제한을 적용한다.
        redis.opsForHash().delete(codeKey(emailId(email), issueId), "hmac");
    }

    public Confirmation checkResetCode(String email, UUID issueId, String candidateHmac) {
        return verifyResetCode(email, issueId, candidateHmac, "check");
    }

    public Confirmation consumeResetCode(String email, UUID issueId, String candidateHmac) {
        return verifyResetCode(email, issueId, candidateHmac, "consume");
    }

    private Confirmation verifyResetCode(String email, UUID issueId, String candidateHmac, String mode) {
        long result = redis.execute(CONFIRM, List.of(codeKey(emailId(email), issueId)),
                issueId.toString(), candidateHmac, Integer.toString(MAX_FAILURES), mode);
        return switch (Math.toIntExact(result)) {
            case 1 -> Confirmation.VERIFIED;
            case 0 -> Confirmation.INVALID;
            case -1 -> Confirmation.EXPIRED;
            default -> throw new IllegalStateException("Unexpected verification result");
        };
    }

    private static RedisScript<Long> script(String name) {
        return RedisScript.of(new ClassPathResource("redis/signup/" + name + ".lua"), Long.class);
    }

    private static String digest(String value) {
        Assert.hasText(value, "Missing verification identifier");
        try {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String emailId(String email) {
        return digest(MemberInputRules.normalizeEmail(email));
    }

    private String codeKey(String id, UUID issueId) {
        return prefix + "code:" + id + ":" + issueId;
    }

    private String cooldownKey(String id) {
        return prefix + "cooldown:" + id;
    }

    private String tokenKey(String token) {
        return prefix + "verified:" + digest(token);
    }

    /** 발급마다 새 UUID를 생성하고 이메일과 UUID를 포함해 계산한 HMAC만 전달한다. 발급 성공 시 0, 제한 시 대기 시간을 반환한다. */
    public Duration tryIssue(String email, String ip, UUID issueId, String codeHmac) {
        String id = emailId(email);
        Assert.hasText(codeHmac, "Missing code HMAC");
        long millis = redis.execute(ISSUE, List.of(codeKey(id, issueId), cooldownKey(id),
                        prefix + "issues:address:" + id,
                        prefix + "issues:pair:" + digest(ip) + ":" + id),
                issueId.toString(), codeHmac, Long.toString(CODE_TTL.toSeconds()),
                Long.toString(COOLDOWN.toSeconds()), Integer.toString(ISSUES_PER_EMAIL),
                Long.toString(REQUEST_WINDOW.toSeconds()), Integer.toString(ISSUES_PER_IP_EMAIL));
        return Duration.ofSeconds(ceilSeconds(millis));
    }

    public Duration countIpRequest(String ip) {
        long millis = redis.execute(REQUEST_LIMIT, List.of(prefix + "requests:ip:" + digest(ip)),
                Integer.toString(REQUESTS_PER_IP), Long.toString(REQUEST_WINDOW.toSeconds()));
        return Duration.ofSeconds(ceilSeconds(millis));
    }

    static long ceilSeconds(long millis) {
        return Math.ceilDiv(Math.max(0, millis), 1000L);
    }

    /** 메일 발송 실패 시 해당 요청이 만든 상태만 해제한다. */
    public void cancelIssue(String email, UUID issueId) {
        String id = emailId(email);
        redis.execute(CANCEL, List.of(codeKey(id, issueId), cooldownKey(id)), issueId.toString());
    }

    public Confirmation confirm(String email, UUID issueId, String candidateHmac, String token) {
        String id = emailId(email);
        Assert.hasText(candidateHmac, "Missing code HMAC");
        long result = redis.execute(CONFIRM, List.of(codeKey(id, issueId), tokenKey(token)),
                issueId.toString(), candidateHmac, Integer.toString(MAX_FAILURES), id,
                Long.toString(TOKEN_TTL.toSeconds()));
        return switch (Math.toIntExact(result)) {
            case 1 -> Confirmation.VERIFIED;
            case 0 -> Confirmation.INVALID;
            case -1 -> Confirmation.EXPIRED;
            default -> throw new IllegalStateException("Verification token collision");
        };
    }

    public Consumption consume(String email, String token) {
        long result = redis.execute(CONSUME, List.of(tokenKey(token)), emailId(email));
        return switch (Math.toIntExact(result)) {
            case 1 -> Consumption.CONSUMED;
            case 0 -> Consumption.MISMATCH;
            case -1 -> Consumption.MISSING;
            default -> throw new IllegalStateException("Unexpected verification result");
        };
    }
}
