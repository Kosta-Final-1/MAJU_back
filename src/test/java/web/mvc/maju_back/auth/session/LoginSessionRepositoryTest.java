package web.mvc.maju_back.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.protocol.Command;
import io.lettuce.core.protocol.CommandType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

import web.mvc.maju_back.auth.exception.InvalidSessionException;

@SpringBootTest(
        classes = {DataRedisAutoConfiguration.class, LoginSessionRepository.class, SessionRedisConfig.class},
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
                "spring.data.redis.host=${REDIS_HOST:localhost}",
                "spring.data.redis.port=${REDIS_PORT:6379}",
                "spring.data.redis.username=${REDIS_USERNAME:default}",
                "spring.data.redis.password=${REDIS_PASSWORD}",
                "spring.data.redis.database=1"
        }
)
@EnabledIfEnvironmentVariable(named = "REDIS_PASSWORD", matches = ".+")
class LoginSessionRepositoryTest {

    @Autowired
    private LoginSessionRepository repository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private final Long memberId = UUID.randomUUID().getMostSignificantBits() | Long.MIN_VALUE;
    private final UUID firstSession = UUID.randomUUID();
    private final UUID secondSession = UUID.randomUUID();

    private final String memberKey = "auth:member:v2:" + memberId + ":sessions";

    private final String issuedKey = "auth:member:v2:" + memberId + ":issued";

    @AfterEach
    void cleanUp() {
        redisTemplate.delete(List.of(memberKey, issuedKey));
    }

    @Test
    void reconnectDoesNotReplaySessionWrites(@Autowired LettuceConnectionFactory factory) {
        ClientOptions options = factory.getClientConfiguration().getClientOptions().orElseThrow();
        assertThat(options.isAutoReconnect()).isTrue();
        assertThat(options.getDisconnectedBehavior()).isEqualTo(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS);
        for (var type : List.of(CommandType.EVAL, CommandType.EVALSHA, CommandType.DEL, CommandType.HDEL)) {
            assertThat(options.getReplayFilter().test(new Command<>(type, null))).isTrue();
        }
        assertThat(options.getReplayFilter().test(new Command<>(CommandType.HEXISTS, null))).isFalse();
    }

    @Test
    void lateFirstSavePreservesExistingSessionAndDoesNotRecordIssuance() {
        Instant now = Instant.now();
        Instant end = now.plusSeconds(60);
        repository.save(firstSession, memberId, now.minusSeconds(10), end);
        Long expiry = expiresAt(firstSession);

        // JWT는 유효하지만 Redis에 도착했을 때 이미 저장 기한이 지난 첫 요청입니다.
        Long result = redisTemplate.execute(
                RedisScript.of(new ClassPathResource("redis/save-session.lua"), Long.class),
                List.of(memberKey, issuedKey), secondSession.toString(), now.toString(),
                Long.toString(end.toEpochMilli()), Long.toString(now.minusSeconds(1).toEpochMilli()));

        assertThat(result).isZero();
        assertThat(redisTemplate.opsForHash().keys(memberKey)).containsExactly(firstSession.toString());
        assertThat(redisTemplate.opsForHash().keys(issuedKey)).containsExactly(firstSession.toString());
        assertThat(expiresAt(firstSession)).isEqualTo(expiry);
    }

    @Test
    void clockSkewDoesNotChangeRedisLifetimeOrPreventLogin() {
        for (int seconds : new int[] {-2, 2}) {
            Clock clock = Clock.offset(Clock.systemUTC(), Duration.ofSeconds(seconds));
            var skewed = new LoginSessionRepository(redisTemplate, Duration.ofSeconds(1), clock);
            UUID id = UUID.randomUUID();
            Instant issued = clock.instant();
            skewed.save(id, memberId, issued, issued.plusSeconds(60));
            assertThat(repository.isActive(id, memberId)).isTrue();
            assertThat(redisTemplate.execute(RedisScript.of(
                    "return redis.call('HPTTL', KEYS[1], 'FIELDS', 1, ARGV[1])[1]", Long.class),
                    List.of(memberKey), id.toString())).isBetween(59000L, 60000L);
        }
    }

    @Test
    void noWriteWhenTimeLookupExhaustsBudget() {
        Instant now = Instant.now();
        repository.save(firstSession, memberId, now, now.plusSeconds(60));
        var timedOut = new LoginSessionRepository(redisTemplate, Duration.ofNanos(1), Clock.systemUTC());
        assertThatThrownBy(() -> timedOut.save(secondSession, memberId, now, now.plusSeconds(60)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(redisTemplate.opsForHash().keys(memberKey)).containsExactly(firstSession.toString());
        assertThat(redisTemplate.opsForHash().keys(issuedKey)).containsExactly(firstSession.toString());
    }

    @Test
    void delayedSaveCannotReplaceNewLoginOrResurrectLoggedOutSession() {
        Instant now = Instant.now();
        Instant end = now.plusSeconds(60);
        repository.save(firstSession, memberId, now, end);
        Long originalExpiry = expiresAt(firstSession);
        repository.save(secondSession, memberId, now, end);

        assertThatThrownBy(() -> repository.save(firstSession, memberId, now, end))
                .isInstanceOf(IllegalStateException.class);
        assertThat(repository.isActive(secondSession, memberId)).isTrue();
        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        repository.revokeAll(memberId);
        assertThatThrownBy(() -> repository.save(secondSession, memberId, now, end))
                .isInstanceOf(IllegalStateException.class);
        assertThat(redisTemplate.hasKey(memberKey)).isFalse();
        assertThat(redisTemplate.execute(RedisScript.of(
                "return redis.call('HPEXPIRETIME', KEYS[1], 'FIELDS', 1, ARGV[1])[1]", Long.class),
                List.of(issuedKey), firstSession.toString())).isEqualTo(originalExpiry);
    }

    private Long expiresAt(UUID sessionId) {
        return redisTemplate.execute(RedisScript.of(
                "return redis.call('HPEXPIRETIME', KEYS[1], 'FIELDS', 1, ARGV[1])[1]", Long.class),
                List.of(memberKey), sessionId.toString());
    }

    @Test
    void newLoginReplacesPreviousSessionAndRejectsDuplicates() {
        Instant now = Instant.now();
        repository.save(firstSession, memberId, now, now.plusSeconds(90));
        assertThat(repository.isActive(firstSession, memberId)).isTrue();
        assertThat(repository.isActive(firstSession, memberId + 1)).isFalse();
        assertThat(redisTemplate.opsForHash().get(memberKey, firstSession.toString())).isEqualTo(now.toString());
        Long originalExpiry = expiresAt(firstSession);
        assertThatThrownBy(() -> repository.save(firstSession, memberId, now, now.plusSeconds(120)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(expiresAt(firstSession)).isEqualTo(originalExpiry);
        repository.save(secondSession, memberId, now, now.plusSeconds(30));
        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(redisTemplate.opsForHash().keys(memberKey)).containsExactly(secondSession.toString());
        assertThat(expiresAt(secondSession)).isBetween(now.plusSeconds(29).toEpochMilli(), now.plusSeconds(31).toEpochMilli());
    }

    @Test
    void expiredReplacementDoesNotRevivePreviousSession() throws InterruptedException {
        Instant now = Instant.now();
        repository.save(firstSession, memberId, now, now.plusSeconds(60));
        repository.save(secondSession, memberId, now, now.plusSeconds(1));
        Thread.sleep(1100);
        assertThat(repository.isActive(secondSession, memberId)).isFalse();
        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(redisTemplate.hasKey(memberKey)).isFalse();
    }

    @Test
    void rejectsExpiredSessionWithoutCreatingKeys() {
        Instant now = Instant.now();

        assertThatThrownBy(() -> repository.save(firstSession, memberId, now.minusSeconds(60), now.minusSeconds(1)))
                .isInstanceOf(IllegalStateException.class);

        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(redisTemplate.hasKey(memberKey)).isFalse();
    }

    @Test
    void revokesOnlyTheRequestedSession() {
        saveTwoSessions();

        repository.revoke(secondSession, memberId + 1);
        assertThat(repository.isActive(secondSession, memberId)).isTrue();

        repository.revoke(firstSession, memberId);

        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(repository.isActive(secondSession, memberId)).isTrue();
        assertThat(redisTemplate.opsForHash().keys(memberKey))
                .containsExactly(secondSession.toString());
    }

    @Test
    void revokesOtherSessionsOnlyIfCurrentSessionIsValid() {
        saveTwoSessions();

        // 이전 다중 로그인 버전에서 남은 필드도 비밀번호 변경 시 정리합니다.
        redisTemplate.opsForHash().put(memberKey, firstSession.toString(), Instant.now().toString());
        assertThatThrownBy(() -> repository.revokeOthers(memberId, UUID.randomUUID()))
                .isInstanceOf(InvalidSessionException.class);
        assertThat(repository.isActive(firstSession, memberId)).isTrue();
        assertThat(repository.isActive(secondSession, memberId)).isTrue();

        Long deadline = expiresAt(secondSession);
        repository.revokeOthers(memberId, secondSession);
        assertThat(expiresAt(secondSession)).isEqualTo(deadline);

        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(repository.isActive(secondSession, memberId)).isTrue();
        assertThat(redisTemplate.opsForHash().keys(memberKey))
                .containsExactly(secondSession.toString());
    }

    @Test
    void revokesAllSessionsAndRemovesMemberIndex() {
        saveTwoSessions();

        repository.revokeAll(memberId);

        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(repository.isActive(secondSession, memberId)).isFalse();
        assertThat(redisTemplate.hasKey(memberKey)).isFalse();
    }

    @Test
    void lostMemberHashInvalidatesEverySessionEvenAfterNewLogin() {
        saveTwoSessions();
        redisTemplate.delete(memberKey);
        Instant now = Instant.now();
        repository.save(UUID.randomUUID(), memberId, now, now.plusSeconds(60));
        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(repository.isActive(secondSession, memberId)).isFalse();
        assertThatThrownBy(() -> repository.revokeOthers(memberId, firstSession))
                .isInstanceOf(InvalidSessionException.class);
    }

    @Test
    void wrongKeyTypeDoesNotAllowAuthenticationOrOverwrite() {
        redisTemplate.opsForValue().set(memberKey, "invalid");
        assertThatThrownBy(() -> repository.isActive(firstSession, memberId))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(this::saveTwoSessions).isInstanceOf(DataAccessException.class);
        assertThat(redisTemplate.opsForValue().get(memberKey)).isEqualTo("invalid");
    }

    private void saveTwoSessions() {
        Instant now = Instant.now();
        repository.save(firstSession, memberId, now, now.plusSeconds(60));
        repository.save(secondSession, memberId, now, now.plusSeconds(60));
    }
}
