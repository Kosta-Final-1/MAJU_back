package web.mvc.maju_back.email.repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;
import org.springframework.util.Assert;
import web.mvc.maju_back.member.domain.MemberInputRules;

import static web.mvc.maju_back.email.policy.EmailVerificationPolicy.*;

@Repository
@RequiredArgsConstructor
public class EmailVerificationRepository {

    public record Remaining(long codeSeconds, long cooldownSeconds) {}

    public enum Confirmation { VERIFIED, INVALID, EXPIRED }
    public enum Consumption { CONSUMED, MISMATCH, MISSING }

    private static final RedisScript<Long> ISSUE = script("issue");
    private static final RedisScript<Long> REQUEST_LIMIT = script("request-limit");
    private static final RedisScript<List> REMAINING = RedisScript.of(
            new ClassPathResource("redis/signup/remaining.lua"), List.class);
    private static final RedisScript<Long> CANCEL = script("cancel");
    private static final RedisScript<Long> CONFIRM = script("confirm");
    private static final RedisScript<Long> CONSUME = script("consume");

    private final StringRedisTemplate redis;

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

    private static String codeKey(String id) {
        return "email:signup:code:" + id;
    }

    private static String cooldownKey(String id) {
        return "email:signup:cooldown:" + id;
    }

    private static String tokenKey(String token) {
        return "email:signup:verified:" + digest(token);
    }

    /** 발급마다 새 UUID를 생성하고 이메일과 UUID를 포함해 계산한 HMAC만 전달한다. 발급 성공 시 0, 제한 시 대기 시간을 반환한다. */
    public Duration tryIssue(String email, UUID issueId, String codeHmac) {
        String id = emailId(email);
        Assert.hasText(codeHmac, "Missing code HMAC");
        long millis = redis.execute(ISSUE, List.of(codeKey(id), cooldownKey(id),
                        "email:signup:issues:address:" + id),
                issueId.toString(), codeHmac, Long.toString(CODE_TTL.toSeconds()),
                Long.toString(COOLDOWN.toSeconds()), Integer.toString(ISSUES_PER_EMAIL),
                Long.toString(REQUEST_WINDOW.toSeconds()));
        return Duration.ofSeconds(ceilSeconds(millis));
    }

    public Duration countIpRequest(String ip) {
        long seconds = redis.execute(REQUEST_LIMIT, List.of("email:signup:requests:ip:" + digest(ip)),
                Integer.toString(REQUESTS_PER_IP), Long.toString(REQUEST_WINDOW.toSeconds()));
        return Duration.ofSeconds(seconds);
    }

    private static long ceilSeconds(long millis) {
        return (Math.max(0, millis) + 999) / 1000;
    }

    public Optional<Remaining> remaining(String email, UUID issueId) {
        String id = emailId(email);
        List<?> values = redis.execute(REMAINING, List.of(codeKey(id), cooldownKey(id)), issueId.toString());
        if (values.isEmpty() || (Long) values.get(0) <= 0) {
            return Optional.empty();
        }
        return Optional.of(new Remaining(ceilSeconds((Long) values.get(0)), ceilSeconds((Long) values.get(1))));
    }

    public Optional<UUID> currentIssue(String email) {
        String value = redis.<String, String>opsForHash().get(codeKey(emailId(email)), "issue");
        return Optional.ofNullable(value).map(UUID::fromString);
    }

    /** 메일 발송 실패 시 해당 요청이 만든 상태만 해제한다. */
    public void cancelIssue(String email, UUID issueId) {
        String id = emailId(email);
        redis.execute(CANCEL, List.of(codeKey(id), cooldownKey(id)), issueId.toString());
    }

    public Confirmation confirm(String email, UUID issueId, String candidateHmac, String token) {
        String id = emailId(email);
        Assert.hasText(candidateHmac, "Missing code HMAC");
        long result = redis.execute(CONFIRM, List.of(codeKey(id), tokenKey(token)),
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
