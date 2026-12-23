package web.mvc.maju_back.email.repository;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class EmailVerificationTimeTest {

    @ParameterizedTest
    @CsvSource({"-2,0", "-1,0", "0,0", "1,1", "999,1", "1000,1", "1001,2", "1400,2", "2000,2"})
    void roundsPositiveRedisMillisecondsUpToWholeSeconds(long millis, long seconds) {
        assertThat(EmailVerificationRepository.ceilSeconds(millis)).isEqualTo(seconds);
    }
}
