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
        assertThat(store.tryIssue(email, issue, "mac")).isZero();
        assertThat(store.currentIssue(" " + email.toUpperCase(java.util.Locale.ROOT))).contains(issue);
        assertThat(redis.getExpire(key("code", email))).isBetween(295L, 300L);
        assertThat(store.remaining(email, issue).orElseThrow().cooldownSeconds()).isBetween(55L, 60L);
        assertThat(store.confirm(email, issue, "mac", token)).isEqualTo(VERIFIED);
        assertThat(store.currentIssue(email)).isEmpty();
        assertThat(redis.getExpire(key("verified", token))).isBetween(1795L, 1800L);
        assertThat(store.consume("other@example.com", token)).isEqualTo(MISMATCH);
        assertThat(store.consume(email, token)).isEqualTo(CONSUMED);
        assertThat(store.consume(email, token)).isEqualTo(MISSING);
    }

    @Test
    void wrongAttemptsDoNotExtendTtlAndFifthRevokesCode() throws Exception {
        store.tryIssue(email, issue, "mac");
        redis.expire(key("code", email), Duration.ofSeconds(20));
        for (int i = 0; i < 4; i++) {
            assertThat(store.confirm(email, issue, "wrong", token)).isEqualTo(INVALID);
        }
        assertThat(redis.getExpire(key("code", email))).isBetween(1L, 20L);
        assertThat(store.confirm(email, issue, "wrong", token)).isEqualTo(EXPIRED);
        assertThat(store.confirm(email, issue, "mac", token)).isEqualTo(EXPIRED);
        assertThat(store.consume(email, token)).isEqualTo(MISSING);
        assertThat(store.tryIssue(email, UUID.randomUUID(), "new")).isPositive();
    }

    @Test
    void lateCancellationAndConfirmationCannotAffectResend() throws Exception {
        store.tryIssue(email, issue, "old");
        redis.expire(key("cooldown", email), Duration.ZERO);
        UUID next = UUID.randomUUID();
        assertThat(store.tryIssue(email, next, "new")).isZero();
        store.cancelIssue(email, issue);
        assertThat(store.remaining(email, issue)).isEmpty();
        assertThat(store.confirm(email, issue, "old", token)).isEqualTo(EXPIRED);
        assertThat(store.currentIssue(email)).contains(next);
        assertThat(store.remaining(email, next).orElseThrow().cooldownSeconds()).isPositive();
        store.cancelIssue(email, next);
        assertThat(store.currentIssue(email)).isEmpty();
        assertThat(store.tryIssue(email, UUID.randomUUID(), "retry")).isZero();
    }

    @Test
    void expiredCodeAndTokenFailClosed() throws Exception {
        store.tryIssue(email, issue, "mac");
        redis.expire(key("code", email), Duration.ZERO);
        assertThat(store.confirm(email, issue, "mac", token)).isEqualTo(EXPIRED);
        store.cancelIssue(email, issue);
        UUID next = UUID.randomUUID();
        store.tryIssue(email, next, "new");
        assertThat(store.confirm(email, next, "new", token)).isEqualTo(VERIFIED);
        redis.expire(key("verified", token), Duration.ZERO);
        assertThat(store.consume(email, token)).isEqualTo(MISSING);
    }

    @Test
    void concurrentRequestsHaveOneWinnerAtEachStep() throws Exception {
        assertOneWinner(() -> store.tryIssue(email, UUID.randomUUID(), "mac").isZero());
        UUID current = store.currentIssue(email).orElseThrow();
        assertOneWinner(() -> store.confirm(email, current, "mac", token) == VERIFIED);
        assertOneWinner(() -> store.consume(email, token) == CONSUMED);
    }

    @Test
    void confirmsOnlyTheMailedCodeAndConsumesTokenOnce() {
        var body = new java.util.concurrent.atomic.AtomicReference<String>();
        var mail = new SignupVerificationMail((to, subject, html) -> body.set(html));
        var service = new EmailVerificationService(store, mail,
                java.util.Base64.getEncoder().encodeToString(new byte[32]));
        var issued = service.issue(" " + email + " ");
        assertThat(issued.expiresInSeconds()).isBetween(295L, 300L);
        var matcher = java.util.regex.Pattern.compile(">([0-9]{6})<").matcher(body.get());
        assertThat(matcher.find()).isTrue();
        String code = matcher.group(1);
        String wrong = code.equals("000000") ? "111111" : "000000";
        assertThatThrownBy(() -> service.confirm(email, wrong))
                .isInstanceOf(EmailVerificationException.class).hasMessage("INVALID_VERIFICATION_CODE");
        var result = service.confirm(email, code);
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
    void issueReturnsActualTimersAfterDelivery() throws Exception {
        String codeKey = key("code", email);
        String cooldownKey = key("cooldown", email);
        var mail = new SignupVerificationMail((to, subject, html) -> {
            redis.expire(codeKey, Duration.ofSeconds(283));
            redis.expire(cooldownKey, Duration.ofSeconds(43));
        });
        var service = new EmailVerificationService(store, mail,
                java.util.Base64.getEncoder().encodeToString(new byte[32]));
        var issued = service.issue(email);
        assertThat(issued.expiresInSeconds()).isBetween(280L, 283L);
        assertThat(issued.resendAfterSeconds()).isBetween(40L, 43L);
        redis.expire(cooldownKey, Duration.ZERO);
        assertThat(store.remaining(email, store.currentIssue(email).orElseThrow()).orElseThrow()
                .cooldownSeconds()).isZero();
    }

    @Test
    void onlyAcceptedIssuesCountAgainstTheHourlyQuota() throws Exception {
        String cooldown = key("cooldown", email);
        assertThat(store.tryIssue(email, issue, "mac")).isZero();
        for (int i = 0; i < 8; i++) {
            assertThat(store.tryIssue(email, UUID.randomUUID(), "blocked").toSeconds()).isBetween(1L, 60L);
        }
        for (int i = 1; i < 5; i++) {
            redis.expire(cooldown, Duration.ZERO);
            assertThat(store.tryIssue(email, UUID.randomUUID(), "allowed")).isZero();
        }
        var last = store.currentIssue(email);
        redis.expire(cooldown, Duration.ZERO);
        assertThat(store.tryIssue(email, UUID.randomUUID(), "blocked").toSeconds()).isBetween(3500L, 3600L);
        assertThat(store.currentIssue(email)).isEqualTo(last);
        redis.expire(key("issues:address", email), Duration.ZERO);
        assertThat(store.tryIssue(email, UUID.randomUUID(), "new window")).isZero();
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
