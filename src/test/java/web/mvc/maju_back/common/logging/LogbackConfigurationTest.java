package web.mvc.maju_back.common.logging;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.util.LogbackMDCAdapter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.zip.GZIPInputStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

class LogbackConfigurationTest {
    @TempDir Path dir;

    @Test
    void separatesRequestAndErrorLogs() throws Exception {
        LoggerContext context = configure("100MB");
        try {
            var app = context.getLogger("web.mvc.maju_back.test");
            app.debug("debug-event");
            app.info("info-event");
            app.warn("warn-event");
            app.error("error-event", new IllegalArgumentException("private-body"));
            var mdc = context.getMDCAdapter();
            mdc.put("traceId", "test-trace");
            mdc.put("memberId", "15");
            mdc.put("visitorId", "test-visitor");
            mdc.put("device", "Mobile");
            mdc.put("os", "Android");
            mdc.put("browser", "Chrome");
            mdc.put("duration", "1250");
            context.getLogger("ACCESS").atInfo().addKeyValue("roomId", 32)
                    .log("POST /api/chat-rooms/32/messages | 201 CREATED");
        } finally {
            context.stop();
        }
        assertThat(read("application")).contains("info-event", "warn-event", "error-event")
                .doesNotContain("debug-event", "test-trace", "PARSER_ERROR");
        assertThat(read("error")).contains("error-event")
                .contains("IllegalArgumentException").doesNotContain("info-event", "warn-event", "test-trace", "private-body");
        assertThat(read("access")).containsOnlyOnce("test-trace")
                .contains("memberId=15 | roomId=32", "201 CREATED")
                .contains("visitorId=test-visitor | device=Mobile | os=Android | browser=Chrome")
                .containsPattern("duration=1250ms [|] [0-9]{4}-[0-9]{2}-[0-9]{2}")
                .doesNotContain("info-event", "error-event");
    }

    @Test
    void rollsYesterdayAndDeletesExpiredArchive() throws Exception {
        var seoul = ZoneId.of("Asia/Seoul");
        var today = LocalDate.now(seoul);
        var yesterday = today.minusDays(1);
        var folder = Files.createDirectories(dir.resolve("application"));
        var active = Files.writeString(folder.resolve("application.log"), "어제 기록");
        Files.setLastModifiedTime(active, FileTime.from(yesterday.atStartOfDay(seoul).toInstant()));
        var expired = Files.createFile(folder.resolve("application-" + today.minusDays(16) + ".0.log.gz"));
        LoggerContext context = configure("100MB");
        try {
            context.getLogger("test").info("오늘 기록");
        } finally {
            context.stop();
        }
        assertThat(folder.resolve("application-" + yesterday + ".0.log.gz")).exists();
        assertThat(expired).doesNotExist();
        assertThat(read("application")).contains("오늘 기록").doesNotContain("어제 기록");
    }

    @Test
    void archivesOversizedFileAsGzip() throws Exception {
        LoggerContext context = configure("1KB");
        try {
            var app = context.getLogger("test");
            app.info("이전 기록 {}", "x".repeat(1100));
            app.info("새 기록");
        } finally {
            context.stop();
        }
        try (var files = Files.list(dir.resolve("application"))) {
            var archive = files.filter(p -> p.toString().endsWith(".log.gz")).findFirst().orElseThrow();
            try (var gzip = new GZIPInputStream(Files.newInputStream(archive))) {
                assertThat(new String(gzip.readAllBytes(), UTF_8)).contains("이전 기록");
            }
        }
        assertThat(read("application")).contains("새 기록").doesNotContain("이전 기록");
    }

    private LoggerContext configure(String size) throws Exception {
        var context = new LoggerContext();
        context.setMDCAdapter(new LogbackMDCAdapter());
        context.putProperty("LOG_PATH", dir.toString());
        context.putProperty("MAJU_LOG_MAX_FILE_SIZE", size);
        var config = new JoranConfigurator();
        config.setContext(context);
        context.start();
        config.doConfigure(getClass().getResource("/logback-spring.xml"));
        return context;
    }

    private String read(String name) throws Exception {
        return Files.readString(dir.resolve(name).resolve(name + ".log"));
    }
}
