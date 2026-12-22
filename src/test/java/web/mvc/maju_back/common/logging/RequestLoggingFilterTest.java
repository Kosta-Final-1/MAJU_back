package web.mvc.maju_back.common.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import web.mvc.maju_back.common.logging.filter.RequestLoggingFilter;
import web.mvc.maju_back.common.logging.support.LoggingContext;
import web.mvc.maju_back.common.logging.support.RequestLogExtractor;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class RequestLoggingFilterTest {
    private final RequestLoggingFilter filter = new RequestLoggingFilter(
            new RequestLogExtractor(RequestMappingHandlerMapping::new));
    private final Logger logger = (Logger) LoggerFactory.getLogger("ACCESS");
    private final ListAppender<ILoggingEvent> events = new ListAppender<>() {
        @Override
        protected void append(ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            super.append(event);
        }
    };

    @BeforeEach
    void capture() {
        events.start();
        logger.addAppender(events);
    }

    @AfterEach
    void release() {
        logger.detachAppender(events);
        events.stop();
        MDC.clear();
    }

    @Test
    void recordsOnlyAllowedNumericIdsAndRestoresCallerContext() throws Exception {
        MDC.put("outer", "preserve");
        var request = new MockHttpServletRequest("DELETE", "/api/chat-rooms/32/messages/private");
        request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE,
                "/api/chat-rooms/{roomId}/messages/{messageId}");
        request.setAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE,
                Map.of("roomId", "32", "messageId", "private\nforged", "other", "42"));
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> response.setStatus(400));
        assertThat(events.list).hasSize(1);
        var event = events.list.getFirst();
        assertThat(event.getFormattedMessage()).contains("/api/chat-rooms/32/messages/{messageId} | 400")
                .doesNotContain("private");
        assertThat(event.getKeyValuePairs()).hasSize(1);
        assertThat(event.getKeyValuePairs().getFirst().key).isEqualTo("roomId");
        assertThat(event.getMDCPropertyMap().get("duration")).matches("[0-9]+");
        assertThat(MDC.getCopyOfContextMap()).containsExactlyEntriesOf(Map.of("outer", "preserve"));
    }

    @Test
    void propagatesFailureWithoutLeakingContextOrRecordingSuccess() {
        var request = new MockHttpServletRequest("GET", "/api/secret");
        var failure = new IllegalArgumentException("private");
        assertThat(assertThrows(IllegalArgumentException.class, () ->
                filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
                    LoggingContext.identify("15");
                    throw failure;
                }))).isSameAs(failure);
        assertThat(events.list).hasSize(1);
        assertThat(events.list.getFirst().getLevel()).isEqualTo(Level.ERROR);
        assertThat(events.list.getFirst().getFormattedMessage()).contains("UNMATCHED | 500")
                .doesNotContain("secret", "private");
        assertThat(MDC.get("memberId")).isNull();
        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    void isolatesConcurrentRequests() throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> runRequest("15", barrier));
            var second = pool.submit(() -> runRequest("27", barrier));
            assertThat(first.get()).isNotEqualTo(second.get());
        }
        assertThat(events.list).extracting(e -> e.getMDCPropertyMap().get("memberId"))
                .containsExactlyInAnyOrder("15", "27");
    }

    private String runRequest(String id, CyclicBarrier barrier) throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/members/me");
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            LoggingContext.identify(id);
            try {
                barrier.await(10, TimeUnit.SECONDS);
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
            assertThat(MDC.get("memberId")).isEqualTo(id);
            req.setAttribute("trace", MDC.get("traceId"));
        });
        assertThat(MDC.get("memberId")).isNull();
        return (String) request.getAttribute("trace");
    }
}
