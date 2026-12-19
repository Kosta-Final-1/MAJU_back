package web.mvc.maju_back.auth.session;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Repository;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.auth.exception.InvalidSessionException;

@Repository
@RequiredArgsConstructor
public class LoginSessionRepository {

    private static final String SESSION_PREFIX = "auth:session:";
    private static final String MEMBER_PREFIX = "auth:member:";

    private static final RedisScript<Long> SAVE_SCRIPT = RedisScript.of(
            new ClassPathResource("redis/save-session.lua"), Long.class);
    private static final RedisScript<Long> REVOKE_SCRIPT = RedisScript.of(
            new ClassPathResource("redis/revoke-session.lua"), Long.class);
    private static final RedisScript<Long> REVOKE_ALL_SCRIPT = RedisScript.of(
            new ClassPathResource("redis/revoke-all-sessions.lua"), Long.class);
    private static final RedisScript<Long> REVOKE_OTHERS_SCRIPT = RedisScript.of(
            new ClassPathResource("redis/revoke-other-sessions.lua"), Long.class);

    private final StringRedisTemplate redisTemplate;

    private String sessionKey(UUID sessionId) {
        return SESSION_PREFIX + sessionId;
    }

    private String memberSessionsKey(Long memberId) {
        return MEMBER_PREFIX + memberId + ":sessions";
    }

    /** 세션 Hash와 회원별 세션 Set을 함께 생성하고 만료 시각을 설정합니다. */
    public void save(UUID sessionId, Long memberId, Instant issuedAt, Instant expiresAt) {
        Long result = redisTemplate.execute(
                SAVE_SCRIPT,
                List.of(sessionKey(sessionId), memberSessionsKey(memberId)),
                memberId.toString(),
                issuedAt.toString(),
                Long.toString(expiresAt.toEpochMilli()),
                sessionId.toString(),
                SESSION_PREFIX
        );
        if (!Long.valueOf(1L).equals(result)) {
            throw new IllegalStateException("Failed to create login session");
        }
    }

    /** 만료되지 않은 세션이 요청한 회원에게 속하는지 확인합니다. */
    public boolean isActive(UUID sessionId, Long memberId) {
        Object storedMemberId = redisTemplate.opsForHash().get(sessionKey(sessionId), "memberId");
        return memberId.toString().equals(storedMemberId);
    }

    /** 세션 ID로 회원 ID를 조회합니다. 만료되거나 폐기된 세션은 존재하지 않습니다. */
    public Optional<Long> findMemberId(UUID sessionId) {
        Object storedMemberId = redisTemplate.opsForHash().get(sessionKey(sessionId), "memberId");
        return Optional.ofNullable(storedMemberId).map(value -> Long.valueOf(value.toString()));
    }

    /** 회원에게 속한 현재 세션과 회원별 Set의 해당 요소를 삭제합니다. */
    public void revoke(UUID sessionId, Long memberId) {
        Long result = redisTemplate.execute(
                REVOKE_SCRIPT,
                List.of(sessionKey(sessionId), memberSessionsKey(memberId)),
                sessionId.toString(),
                memberId.toString()
        );
        if (!Long.valueOf(1L).equals(result)) {
            throw new IllegalStateException("Failed to revoke login session");
        }
    }

    /** 회원의 모든 로그인 세션과 회원별 Set을 삭제합니다. */
    public void revokeAll(Long memberId) {
        Long result = redisTemplate.execute(
                REVOKE_ALL_SCRIPT,
                List.of(memberSessionsKey(memberId)),
                SESSION_PREFIX,
                memberId.toString()
        );
        if (result == null || result < 0) {
            throw new IllegalStateException("Failed to revoke member login sessions");
        }
    }

    /** 현재 세션의 유효성을 검증하고 나머지 세션만 삭제합니다. */
    public void revokeOthers(Long memberId, UUID currentSessionId) {
        Long result = redisTemplate.execute(
                REVOKE_OTHERS_SCRIPT,
                List.of(memberSessionsKey(memberId), sessionKey(currentSessionId)),
                SESSION_PREFIX,
                currentSessionId.toString(),
                memberId.toString()
        );
        if (Long.valueOf(-1L).equals(result)) {
            throw new InvalidSessionException();
        }
        if (result == null || result < 0) {
            throw new IllegalStateException("Failed to revoke other login sessions");
        }
    }
}
