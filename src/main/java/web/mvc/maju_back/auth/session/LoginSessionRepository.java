package web.mvc.maju_back.auth.session;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import web.mvc.maju_back.auth.exception.InvalidSessionException;
import web.mvc.maju_back.auth.exception.SessionStoreUnavailableException;

@Repository
public class LoginSessionRepository {

    private static final RedisScript<Long> SAVE_SCRIPT = RedisScript.of(
            new ClassPathResource("redis/save-session.lua"), Long.class);
    private static final RedisScript<Long> REVOKE_OTHERS_SCRIPT = RedisScript.of(
            new ClassPathResource("redis/revoke-other-sessions.lua"), Long.class);

    private final StringRedisTemplate redisTemplate;
    private final Duration commandTimeout;
    private final Clock clock;

    @Autowired
    public LoginSessionRepository(StringRedisTemplate redisTemplate, LettuceConnectionFactory factory) {
        this(redisTemplate, factory.getClientConfiguration().getCommandTimeout(), Clock.systemUTC());
    }

    LoginSessionRepository(StringRedisTemplate redisTemplate, Duration commandTimeout, Clock clock) {
        this.redisTemplate = redisTemplate;
        this.commandTimeout = commandTimeout;
        this.clock = clock;
    }

    private <T> T execute(Supplier<T> operation) {
        try {
            return operation.get();
        } catch (DataAccessException failure) {
            throw new SessionStoreUnavailableException(failure);
        }
    }

    // 기존 Set과 구분하되 배포 시 auth:member:*:sessions 패턴으로 함께 정리합니다.
    private String memberSessionsKey(Long memberId) {
        return "auth:member:v2:" + memberId + ":sessions";
    }

    private record RedisTime(long millis, long startedNanos) {}

    public void save(UUID sessionId, Long memberId, Instant issuedAt, Instant expiresAt) {
        RedisTime sample = execute(() -> redisTemplate.execute((RedisCallback<RedisTime>) connection -> {
            // 최초 연결은 connect-timeout으로 제한하고, 명령 기한은 TIME 전송 직전부터 계산합니다.
            var commands = connection.serverCommands();
            long started = System.nanoTime();
            Long millis = commands.time(TimeUnit.MILLISECONDS);
            return millis == null ? null : new RedisTime(millis, started);
        }));
        if (sample == null) {
            throw new IllegalStateException("Redis TIME unavailable");
        }
        Duration lifetime = Duration.between(clock.instant(), expiresAt);
        Duration remaining = commandTimeout.minusNanos(System.nanoTime() - sample.startedNanos());
        if (remaining.toMillis() <= 0 || lifetime.toMillis() <= 0) {
            throw new IllegalStateException("Login session save window expired");
        }
        // TIME 왕복 시간을 제외한 저장 기한과 JWT 잔여 수명을 Redis 시각 기준으로 변환합니다.
        long deadlineMillis = sample.millis() + remaining.toMillis();
        long redisExpiryMillis = sample.millis() + lifetime.toMillis();
        Long result = execute(() -> redisTemplate.execute(
                SAVE_SCRIPT, List.of(memberSessionsKey(memberId), "auth:member:v2:" + memberId + ":issued"),
                sessionId.toString(), issuedAt.toString(), Long.toString(redisExpiryMillis),
                Long.toString(deadlineMillis)
        ));
        if (!Long.valueOf(1L).equals(result)) {
            throw new IllegalStateException("Failed to create login session");
        }
    }

    public boolean isActive(UUID sessionId, Long memberId) {
        return execute(() -> Boolean.TRUE.equals(redisTemplate.opsForHash()
                .hasKey(memberSessionsKey(memberId), sessionId.toString())));
    }

    public void revoke(UUID sessionId, Long memberId) {
        execute(() -> redisTemplate.opsForHash().delete(memberSessionsKey(memberId), sessionId.toString()));
    }

    public void revokeAll(Long memberId) {
        execute(() -> redisTemplate.delete(memberSessionsKey(memberId)));
    }

    public void revokeOthers(Long memberId, UUID currentSessionId) {
        Long result = execute(() -> redisTemplate.execute(
                REVOKE_OTHERS_SCRIPT, List.of(memberSessionsKey(memberId)), currentSessionId.toString()
        ));
        if (Long.valueOf(-1L).equals(result)) {
            throw new InvalidSessionException();
        }
        if (result == null || result < 0) {
            throw new IllegalStateException("Failed to revoke other login sessions");
        }
    }
}
