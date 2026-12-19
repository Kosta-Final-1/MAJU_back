package web.mvc.maju_back.redis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

@SpringBootTest(
        classes = DataRedisAutoConfiguration.class,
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
class RedisConnectionTest {

    @Autowired
    private StringRedisTemplate redisTemplate;

    private final String key = "test:redis:" + UUID.randomUUID();

    @AfterEach
    void cleanUp() {
        redisTemplate.delete(key);
    }

    @Test
    void connectionTest() {
        String response = redisTemplate.execute((RedisCallback<String>) connection -> connection.ping());

        assertThat(response).isEqualTo("PONG");
    }

    @Test
    void stringTest() {
        redisTemplate.opsForValue().set(key, "1001", Duration.ofMinutes(1));

        assertThat(redisTemplate.opsForValue().get(key)).isEqualTo("1001");

        redisTemplate.delete(key);
        assertThat(redisTemplate.opsForValue().get(key)).isNull();
    }

    @Test
    void hashTest() {
        redisTemplate.opsForHash().put(key, "memberId", "1001");
        redisTemplate.opsForHash().put(key, "device", "Chrome");
        redisTemplate.expire(key, Duration.ofMinutes(1));

        assertThat(redisTemplate.opsForHash().get(key, "memberId")).isEqualTo("1001");
        assertThat(redisTemplate.opsForHash().get(key, "device")).isEqualTo("Chrome");

        redisTemplate.opsForHash().delete(key, "device");
        assertThat(redisTemplate.opsForHash().get(key, "device")).isNull();
        assertThat(redisTemplate.opsForHash().get(key, "memberId")).isEqualTo("1001");
    }

    @Test
    void setTest() {
        redisTemplate.opsForSet().add(key, "abc123", "def456", "abc123");
        redisTemplate.expire(key, Duration.ofMinutes(1));

        assertThat(redisTemplate.opsForSet().members(key))
                .containsExactlyInAnyOrder("abc123", "def456");

        redisTemplate.opsForSet().remove(key, "def456");
        assertThat(redisTemplate.opsForSet().members(key)).containsExactly("abc123");
    }

    @Test
    void ttlTest() {
        redisTemplate.opsForValue().set(key, "temporary", Duration.ofSeconds(2));

        assertThat(redisTemplate.getExpire(key, TimeUnit.MILLISECONDS)).isBetween(1L, 2000L);

        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            while (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
                Thread.sleep(50);
            }
        });

        assertThat(redisTemplate.opsForValue().get(key)).isNull();
    }
}
