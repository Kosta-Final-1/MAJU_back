package web.mvc.maju_back.common.config;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.function.Function;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.JacksonModule;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

@Configuration
public class ApiTimeJsonConfig {

    private static final DateTimeFormatter API_TIME_FORMAT =
            DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(ZoneId.of("Asia/Seoul"));

    /** API의 시각 값을 한국 시간과 UTC 오프셋이 포함된 ISO 8601 문자열로 출력합니다. */
    @Bean
    public JacksonModule apiTimeModule() {
        var module = new SimpleModule("api-time");
        module.addSerializer(Instant.class, timestampSerializer(Function.identity()));
        module.addSerializer(OffsetDateTime.class, timestampSerializer(OffsetDateTime::toInstant));
        module.addSerializer(ZonedDateTime.class, timestampSerializer(ZonedDateTime::toInstant));
        module.addSerializer(Date.class, timestampSerializer(date -> Instant.ofEpochMilli(date.getTime())));
        return module;
    }

    private static <T> ValueSerializer<T> timestampSerializer(Function<T, Instant> toInstant) {
        return new ValueSerializer<>() {
            @Override
            public void serialize(T value, JsonGenerator generator, SerializationContext context) {
                generator.writeString(API_TIME_FORMAT.format(toInstant.apply(value)));
            }
        };
    }
}
