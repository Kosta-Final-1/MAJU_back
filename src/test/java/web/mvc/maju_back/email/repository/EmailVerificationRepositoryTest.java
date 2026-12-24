package web.mvc.maju_back.email.repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import web.mvc.maju_back.email.support.VerificationCodeGenerator;
import web.mvc.maju_back.email.exception.EmailVerificationException;
import web.mvc.maju_back.email.service.EmailVerificationService;
import web.mvc.maju_back.email.service.SignupVerificationMail;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import static org.assertj.core.api.Assertions.assertThat;
import static web.mvc.maju_back.email.repository.EmailVerificationRepository.Confirmation.*;
import static web.mvc.maju_back.email.repository.EmailVerificationRepository.Consumption.*;

// 격리된 로컬 Redis 포트를 지정한 경우만 실행한다.
@EnabledIfEnvironmentVariable(named = "MAJU_TEST_REDIS_PORT", matches = "[0-9]+")
class EmailVerificationRepositoryTest {
    private static LettuceConnectionFactory factory;
    private static StringRedisTemplate redis;
    private static EmailVerificationRepository store;
    private final String email = UUID.randomUUID() + "@example.com";
    private final UUID issue = UUID.randomUUID();
    private final String token = UUID.randomUUID().toString();

    @BeforeAll
    static void connect() {
        factory = new LettuceConnectionFactory("127.0.0.1",
                Integer.parseInt(System.getenv("MAJU_TEST_REDIS_PORT")));
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
        store = new EmailVerificationRepository(redis);
    }

    @Test
    void resetCodeIsSingleUseAndSeparateFromSignup() {
        var reset = EmailVerificationRepository.passwordReset(redis);
        assertThat(reset.tryIssue(email, "127.0.0.1", issue, "digest")).isZero();
        assertThat(store.confirm(email, issue, "digest", token)).isEqualTo(EXPIRED);
        assertThat(reset.checkResetCode(email, issue, "digest")).isEqualTo(VERIFIED);
        assertThat(reset.checkResetCode(email, issue, "digest")).isEqualTo(VERIFIED);
        assertThat(reset.consumeResetCode(email, issue, "digest")).isEqualTo(VERIFIED);
        assertThat(reset.consumeResetCode(email, issue, "digest")).isEqualTo(EXPIRED);
    }

    @Test
    void failedDeliveryKeepsCooldown() {
        var reset = EmailVerificationRepository.passwordReset(redis);
        assertThat(reset.tryIssue(email, "127.0.0.1", issue, "digest")).isZero();
        reset.discardResetCode(email, issue);
        assertThat(reset.checkResetCode(email, issue, "digest")).isEqualTo(INVALID);
        assertThat(reset.tryIssue(email, "127.0.0.1", UUID.randomUUID(), "new")).isPositive();
    }

    @Test
    void precheckCountsEachFailureOnce() {
        var reset = EmailVerificationRepository.passwordReset(redis);
        assertThat(reset.tryIssue(email, "127.0.0.1", issue, "digest")).isZero();
        for (int attempt = 1; attempt < 5; attempt++) {
            assertThat(reset.checkResetCode(email, issue, "wrong")).isEqualTo(INVALID);
        }
        assertThat(reset.checkResetCode(email, issue, "wrong")).isEqualTo(EXPIRED);
        assertThat(reset.consumeResetCode(email, issue, "digest")).isEqualTo(EXPIRED);
    }

    @AfterAll
    static void close() {
        factory.destroy();
    }

    private String key(String kind, String value) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        return "email:signup:" + kind + ":" + HexFormat.of().formatHex(hash);
    }

    @Test
    void confirmsAndConsumesOnlyForNormalizedOwner() throws Exception {
        assertThat(store.tryIssue(email, "ip", issue, "mac")).isZero();
        assertThat(redis.getExpire(key("code", email) + ":" + issue)).isBetween(1L, 300L);
        assertThat(redis.getExpire(key("cooldown", email))).isBetween(1L, 60L);
        assertThat(store.confirm(" " + email.toUpperCase(java.util.Locale.ROOT), issue, "mac", token)).isEqualTo(VERIFIED);
        assertThat(redis.hasKey(key("code", email) + ":" + issue)).isFalse();
        assertThat(redis.getExpire(key("verified", token))).isBetween(1L, 1800L);
        assertThat(store.consume("other@example.com", token)).isEqualTo(MISMATCH);
        assertThat(store.consume(email, token)).isEqualTo(CONSUMED);
        assertThat(store.consume(email, token)).isEqualTo(MISSING);
    }

    @Test
    void wrongAttemptsDoNotExtendTtlAndFifthRevokesCode() throws Exception {
        store.tryIssue(email, "ip", issue, "mac");
        redis.expire(key("code", email) + ":" + issue, Duration.ofSeconds(20));
        for (int i = 0; i < 4; i++) {
            assertThat(store.confirm(email, issue, "wrong", token)).isEqualTo(INVALID);
        }
        assertThat(redis.getExpire(key("code", email) + ":" + issue)).isBetween(1L, 20L);
        assertThat(store.confirm(email, issue, "wrong", token)).isEqualTo(EXPIRED);
        assertThat(store.confirm(email, issue, "mac", token)).isEqualTo(EXPIRED);
        assertThat(store.consume(email, token)).isEqualTo(MISSING);
        assertThat(store.tryIssue(email, "ip", UUID.randomUUID(), "new")).isPositive();
    }

    @Test
    void lateCancellationAndConfirmationCannotAffectResend() throws Exception {
        store.tryIssue(email, "ip", issue, "old");
        redis.expire(key("cooldown", email), Duration.ZERO);
        UUID next = UUID.randomUUID();
        assertThat(store.tryIssue(email, "ip", next, "new")).isZero();
        store.cancelIssue(email, issue);
        assertThat(redis.hasKey(key("code", email) + ":" + issue)).isFalse();
        assertThat(store.confirm(email, issue, "old", token)).isEqualTo(EXPIRED);
        assertThat(redis.hasKey(key("code", email) + ":" + next)).isTrue();
        assertThat(redis.opsForValue().get(key("cooldown", email))).isEqualTo(next.toString());
        store.cancelIssue(email, next);
        assertThat(redis.hasKey(key("code", email) + ":" + next)).isFalse();
        assertThat(store.tryIssue(email, "ip", UUID.randomUUID(), "retry")).isZero();
    }

    @Test
    void expiredCodeAndTokenFailClosed() throws Exception {
        store.tryIssue(email, "ip", issue, "mac");
        redis.expire(key("code", email) + ":" + issue, Duration.ZERO);
        assertThat(store.confirm(email, issue, "mac", token)).isEqualTo(EXPIRED);
        store.cancelIssue(email, issue);
        UUID next = UUID.randomUUID();
        store.tryIssue(email, "ip", next, "new");
        assertThat(store.confirm(email, next, "new", token)).isEqualTo(VERIFIED);
        redis.expire(key("verified", token), Duration.ZERO);
        assertThat(store.consume(email, token)).isEqualTo(MISSING);
    }

    @Test
    void concurrentRequestsHaveOneWinnerAtEachStep() throws Exception {
        assertOneWinner(() -> store.tryIssue(email, "ip", UUID.randomUUID(), "mac").isZero());
        UUID current = UUID.fromString(redis.opsForValue().get(key("cooldown", email)));
        assertOneWinner(() -> store.confirm(email, current, "mac", token) == VERIFIED);
        assertOneWinner(() -> store.consume(email, token) == CONSUMED);
    }

    @Test
    void confirmsOnlyTheMailedCodeAndConsumesTokenOnce() {
        var body = new java.util.concurrent.atomic.AtomicReference<String>();
        var mail = new SignupVerificationMail((to, subject, html) -> body.set(html));
        var service = new EmailVerificationService(store, mail,
                new VerificationCodeGenerator(java.util.Base64.getEncoder().encodeToString(new byte[32])));
        var issued = service.issue(" " + email + " ", "ip");
        assertThat(issued.expiresInSeconds()).isBetween(1L, 300L);
        var matcher = java.util.regex.Pattern.compile(">([0-9]{6})<").matcher(body.get());
        assertThat(matcher.find()).isTrue();
        String code = matcher.group(1);
        String wrong = code.equals("000000") ? "111111" : "000000";
        assertThatThrownBy(() -> service.confirm(email, issued.verificationId(), wrong))
                .isInstanceOf(EmailVerificationException.class).hasMessage("INVALID_VERIFICATION_CODE");
        var result = service.confirm(email, issued.verificationId(), code);
        assertThat(result.expiresInSeconds()).isEqualTo(1800);
        assertThat(result.verificationToken()).matches("[A-Za-z0-9_-]{43}");
        assertThat(result.toString()).doesNotContain(result.verificationToken());
        assertThatThrownBy(() -> service.consume("other@example.com", result.verificationToken()))
                .hasMessage("INVALID_VERIFICATION_TOKEN");
        service.consume(email, result.verificationToken());
        assertThatThrownBy(() -> service.consume(email, result.verificationToken()))
                .hasMessage("VERIFICATION_TOKEN_EXPIRED");
    }

    @Test
    void onlyAcceptedIssuesCountAgainstTheHourlyQuota() throws Exception {
        String cooldown = key("cooldown", email);
        assertThat(store.tryIssue(email, "ip", issue, "mac")).isZero();
        for (int i = 0; i < 8; i++) {
            assertThat(store.tryIssue(email, "ip", UUID.randomUUID(), "blocked").toSeconds()).isBetween(1L, 60L);
        }
        for (int i = 1; i < 5; i++) {
            redis.expire(cooldown, Duration.ZERO);
            assertThat(store.tryIssue(email, "ip", UUID.randomUUID(), "allowed")).isZero();
        }
        redis.expire(cooldown, Duration.ZERO);
        assertThat(store.tryIssue(email, "ip", UUID.randomUUID(), "blocked").toSeconds()).isBetween(61L, 3600L);
        // 동일 IP가 한도를 채워도 다른 IP에서 기존 발급 건과 독립적으로 발급할 수 있다.
        for (int i = 0; i < 5; i++) {
            assertThat(store.tryIssue(email, "other", UUID.randomUUID(), "allowed")).isZero();
            redis.expire(cooldown, Duration.ZERO);
        }
        assertThat(store.tryIssue(email, "third", UUID.randomUUID(), "blocked")).isPositive();
        assertThat(store.confirm(email, issue, "mac", token)).isEqualTo(VERIFIED);
        redis.expire(key("issues:address", email), Duration.ZERO);
        assertThat(store.tryIssue(email, "third", UUID.randomUUID(), "new window")).isZero();
    }

    @Test
    void failedAttemptsOnNewIssueLeaveOlderIssueUsable() throws Exception {
        store.tryIssue(email, "first", issue, "original");
        redis.expire(key("cooldown", email), Duration.ZERO);
        UUID other = UUID.randomUUID();
        assertThat(store.tryIssue(email, "second", other, "new")).isZero();
        for (int i = 0; i < 5; i++) {
            store.confirm(email, other, "wrong", token);
        }
        assertThat(redis.hasKey(key("code", email) + ":" + other)).isFalse();
        assertThat(store.confirm(email, issue, "original", token)).isEqualTo(VERIFIED);
    }

    @Test
    void ipLimitReturnsRemainingWindowInSeconds() throws Exception {
        String ipKey = key("requests:ip", email);
        redis.opsForValue().set(ipKey, "30", Duration.ofMinutes(2));
        assertThat(store.countIpRequest(email).toSeconds()).isBetween(1L, 120L);
    }

    private void assertOneWinner(Callable<Boolean> operation) throws Exception {
        var barrier = new CyclicBarrier(2);
        Callable<Boolean> task = () -> {
            barrier.await();
            return operation.call();
        };
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(task);
            var second = executor.submit(task);
            assertThat(first.get() ^ second.get()).isTrue();
        }
    }
}
