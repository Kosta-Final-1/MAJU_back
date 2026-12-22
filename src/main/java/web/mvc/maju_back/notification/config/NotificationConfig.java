package web.mvc.maju_back.notification.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class NotificationConfig {

    /** 시간 계산을 테스트에서 고정할 수 있게 Clock을 주입받아 쓴다. 서버 기준 시각은 UTC다. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
