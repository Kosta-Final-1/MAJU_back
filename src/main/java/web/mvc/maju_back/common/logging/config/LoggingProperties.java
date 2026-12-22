package web.mvc.maju_back.common.logging.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.Name;

@ConfigurationProperties("app.logging.slow")
public record LoggingProperties(
        @Name("default") @DefaultValue("1s") Duration general,
        @DefaultValue("2s") Duration auth,
        @DefaultValue("10s") Duration ai,
        @DefaultValue("30s") Duration analysis,
        @DefaultValue("3s") Duration embedding
) {
    public LoggingProperties {
        for (Duration threshold : List.of(general, auth, ai, analysis, embedding)) {
            if (threshold.isNegative() || threshold.isZero()) {
                throw new IllegalArgumentException("app.logging.slow 기준은 0보다 커야 합니다.");
            }
        }
    }
}
