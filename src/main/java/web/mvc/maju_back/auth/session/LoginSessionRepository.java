package web.mvc.maju_back.auth.session;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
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

    public LoginSessionRepository(StringRedisTemplate redisTemplate, LettuceConnectionFactory factory) {
        this.redisTemplate = redisTemplate;
        this.commandTimeout = factory.getClientConfiguration().getCommandTimeout();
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

    public void save(UUID sessionId, Long memberId, Instant issuedAt, Instant expiresAt) {
        // 회원 잠금 대기 시간은 제외하고 Redis 요청 직전부터 실행 기한을 계산합니다.
        long deadlineMillis = Instant.now().plus(commandTimeout).toEpochMilli();
        Long result = execute(() -> redisTemplate.execute(
                SAVE_SCRIPT, List.of(memberSessionsKey(memberId), "auth:member:v2:" + memberId + ":issued"),
                sessionId.toString(), issuedAt.toString(), Long.toString(expiresAt.toEpochMilli()),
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
