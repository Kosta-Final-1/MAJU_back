package web.mvc.maju_back.common.logging.aspect;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import web.mvc.maju_back.chat.ai.SpringAiChatReplyGenerator;
import web.mvc.maju_back.common.logging.config.LoggingProperties;

class ExecutionLoggingAspectTest {
    private final AtomicLong nanos = new AtomicLong();
    private final ExecutionLoggingAspect aspect = new ExecutionLoggingAspect(new LoggingProperties(
            Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(10),
            Duration.ofSeconds(30), Duration.ofSeconds(3)), nanos::get);
    private final Logger logger = (Logger) LoggerFactory.getLogger(ExecutionLoggingAspect.class);
    private final ListAppender<ILoggingEvent> events = new ListAppender<>() {
        @Override
        protected void append(ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            super.append(event);
        }
    };
    private Level previous;

    @BeforeEach
    void capture() {
        previous = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        events.start();
        logger.addAppender(events);
    }

    @AfterEach
    void cleanup() {
        logger.setLevel(previous);
        logger.detachAppender(events);
        events.stop();
        MDC.clear();
    }

    @Test
    void warnsOnlyForSlowChildAndRestoresMdc() throws Throwable {
        var outer = point(this, "outer");
        var middle = point(this, "middle");
        var child = point(mock(SpringAiChatReplyGenerator.class), "generate");
        Object result = new Object();
        when(child.proceed()).thenAnswer(invocation -> {
            nanos.addAndGet(Duration.ofSeconds(10).toNanos());
            return result;
        });
        when(middle.proceed()).thenAnswer(invocation -> {
            nanos.addAndGet(Duration.ofMillis(100).toNanos());
            return aspect.measure(child);
        });
        when(outer.proceed()).thenAnswer(invocation -> {
            nanos.addAndGet(Duration.ofMillis(200).toNanos());
            return aspect.measure(middle);
        });
        MDC.put("traceId", "trace");
        MDC.put("memberId", "15");
        MDC.put("type", "JOB");
        MDC.put("duration", "42");
        assertThat(aspect.measure(outer)).isSameAs(result);
        assertThat(events.list).extracting(ILoggingEvent::getLevel)
                .containsExactly(Level.WARN, Level.DEBUG, Level.DEBUG);
        assertThat(events.list.getFirst().getFormattedMessage()).contains("generate", "SLOW_EXECUTION");
        assertThat(events.list.getLast().getFormattedMessage()).contains("selfDuration=200ms");
        assertThat(events.list.getLast().getMDCPropertyMap()).containsEntry("duration", "10300")
                .containsEntry("type", "SERVICE").containsEntry("traceId", "trace").containsEntry("memberId", "15");
        assertThat(MDC.get("type")).isEqualTo("JOB");
        assertThat(MDC.get("duration")).isEqualTo("42");
    }

    @Test
    void preservesExceptionAndNeverLogsItsMessageOrStack() throws Throwable {
        var failure = new IllegalStateException("sensitive-data");
        var point = point(this, "failing");
        when(point.proceed()).thenThrow(failure);
        assertThat(assertThrows(IllegalStateException.class, () -> aspect.measure(point))).isSameAs(failure);
        assertThat(events.list.getFirst().getFormattedMessage()).contains("IllegalStateException")
                .doesNotContain("sensitive-data");
        assertThat(events.list.getFirst().getThrowableProxy()).isNull();
        assertThat(MDC.get("type")).isNull();
        assertThat(MDC.get("duration")).isNull();
    }

    @Test
    void productionSuppressesNormalAiCalls() throws Throwable {
        logger.setLevel(Level.INFO);
        var point = point(mock(SpringAiChatReplyGenerator.class), "generate");
        when(point.proceed()).thenAnswer(invocation -> nanos.addAndGet(Duration.ofSeconds(9).toNanos()));
        aspect.measure(point);
        assertThat(events.list).isEmpty();
    }

    private ProceedingJoinPoint point(Object target, String name) {
        var point = mock(ProceedingJoinPoint.class);
        var signature = mock(Signature.class);
        when(point.getTarget()).thenReturn(target);
        when(point.getSignature()).thenReturn(signature);
        when(signature.getName()).thenReturn(name);
        return point;
    }
}
