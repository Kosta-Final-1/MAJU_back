package web.mvc.maju_back.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;

import web.mvc.maju_back.auth.exception.InvalidSessionException;

@SpringBootTest(
        classes = {DataRedisAutoConfiguration.class, LoginSessionRepository.class},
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

    @AfterEach
    void cleanUp() {
        redisTemplate.delete("auth:session:" + firstSession);
        redisTemplate.delete("auth:session:" + secondSession);
        redisTemplate.delete("auth:member:" + memberId + ":sessions");
    }

    @Test
    void savesSessionsWithExpirationAndPrunesExpiredIndexEntries() {
        Instant now = Instant.now();
        String memberKey = "auth:member:" + memberId + ":sessions";
        redisTemplate.opsForSet().add(memberKey, UUID.randomUUID().toString());

        repository.save(firstSession, memberId, now, now.plusSeconds(90));
        repository.save(secondSession, memberId, now, now.plusSeconds(30));

        assertThat(repository.isActive(firstSession, memberId)).isTrue();
        assertThat(repository.isActive(firstSession, memberId + 1)).isFalse();
        assertThat(redisTemplate.opsForHash().get("auth:session:" + firstSession, "createdAt"))
                .isEqualTo(now.toString());
        assertThat(redisTemplate.opsForSet().members(memberKey))
                .containsExactlyInAnyOrder(firstSession.toString(), secondSession.toString());
        assertThat(redisTemplate.getExpire(memberKey, TimeUnit.MILLISECONDS)).isGreaterThan(60_000L);
        assertThat(redisTemplate.getExpire("auth:session:" + secondSession, TimeUnit.MILLISECONDS))
                .isBetween(1L, 30_000L);
        assertThatThrownBy(() -> repository.save(firstSession, memberId, now, now.plusSeconds(120)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsExpiredSessionWithoutCreatingKeys() {
        Instant now = Instant.now();

        assertThatThrownBy(() -> repository.save(firstSession, memberId, now.minusSeconds(60), now.minusSeconds(1)))
                .isInstanceOf(IllegalStateException.class);

        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(redisTemplate.hasKey("auth:member:" + memberId + ":sessions")).isFalse();
    }

    @Test
    void revokesOnlyTheRequestedSession() {
        saveTwoSessions();

        repository.revoke(firstSession, memberId + 1);
        assertThat(repository.isActive(firstSession, memberId)).isTrue();

        repository.revoke(firstSession, memberId);

        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(repository.isActive(secondSession, memberId)).isTrue();
        assertThat(redisTemplate.opsForSet().members("auth:member:" + memberId + ":sessions"))
                .containsExactly(secondSession.toString());
    }

    @Test
    void revokesOtherSessionsOnlyIfCurrentSessionIsValid() {
        saveTwoSessions();

        assertThatThrownBy(() -> repository.revokeOthers(memberId, UUID.randomUUID()))
                .isInstanceOf(InvalidSessionException.class);
        assertThat(repository.isActive(firstSession, memberId)).isTrue();
        assertThat(repository.isActive(secondSession, memberId)).isTrue();

        repository.revokeOthers(memberId, firstSession);

        assertThat(repository.isActive(firstSession, memberId)).isTrue();
        assertThat(repository.isActive(secondSession, memberId)).isFalse();
        assertThat(redisTemplate.opsForSet().members("auth:member:" + memberId + ":sessions"))
                .containsExactly(firstSession.toString());
    }

    @Test
    void revokesAllSessionsAndRemovesMemberIndex() {
        saveTwoSessions();

        repository.revokeAll(memberId);

        assertThat(repository.isActive(firstSession, memberId)).isFalse();
        assertThat(repository.isActive(secondSession, memberId)).isFalse();
        assertThat(redisTemplate.hasKey("auth:member:" + memberId + ":sessions")).isFalse();
    }

    @Test
    void invalidMemberIndexPreventsPartialLogout() {
        saveTwoSessions();
        String memberKey = "auth:member:" + memberId + ":sessions";
        redisTemplate.delete(memberKey);
        redisTemplate.opsForValue().set(memberKey, "invalid-index");

        assertThatThrownBy(() -> repository.revoke(firstSession, memberId))
                .isInstanceOf(DataAccessException.class);

        assertThat(repository.isActive(firstSession, memberId)).isTrue();
        assertThat(repository.isActive(secondSession, memberId)).isTrue();
    }

    @Test
    void invalidSessionTypePreventsPartialRevokeAll() {
        saveTwoSessions();
        redisTemplate.opsForValue().set("auth:session:" + secondSession, "invalid-session");

        assertThatThrownBy(() -> repository.revokeAll(memberId))
                .isInstanceOf(DataAccessException.class);

        assertThat(repository.isActive(firstSession, memberId)).isTrue();
        assertThat(redisTemplate.opsForSet().members("auth:member:" + memberId + ":sessions"))
                .containsExactlyInAnyOrder(firstSession.toString(), secondSession.toString());
    }

    private void saveTwoSessions() {
        Instant now = Instant.now();
        repository.save(firstSession, memberId, now, now.plusSeconds(60));
        repository.save(secondSession, memberId, now, now.plusSeconds(60));
    }
}
