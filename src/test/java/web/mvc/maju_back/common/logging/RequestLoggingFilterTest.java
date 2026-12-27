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
            new RequestLogExtractor(RequestMappingHandlerMapping::new), "10.0.1.0/24");
    private final Logger logger = (Logger) LoggerFactory.getLogger("ACCESS");
    private final ListAppender<ILoggingEvent> events = new ListAppender<>() {
        @Override
        protected void append(ILoggingEvent event) {
            event.prepareForDeferredProcessing();
            super.append(event);
        }
    };

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "10.0.1.5, '192.0.2.1, 203.0.113.9:1234', 203.0.113.9",
            "10.0.1.5, [2001:db8::1]:443, 2001:db8::1",
            "10.0.1.5, invalid, 10.0.1.5",
            "192.0.2.2, 203.0.113.9, 192.0.2.2"
    })
    void logsOnlyValidatedClientIp(String peer, String header, String expected) throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/personas");
        request.setRemoteAddr(peer);
        request.addHeader("X-Forwarded-For", "192.0.2.55");
        request.addHeader("X-Forwarded-For", header);
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {});
        assertThat(events.list.getFirst().getMDCPropertyMap()).containsEntry("clientIp", expected);
        assertThat(MDC.get("clientIp")).isNull();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "10.0.1.5, /api/health, ELB-HealthChecker/2.0, false, 200, 0",
            "10.0.1.5, /api/health, ELB-HealthChecker/2.0, false, 503, 1",
            "10.0.1.5, /api/health, ELB-HealthChecker/2.0, true, 200, 1",
            "10.0.1.5, /api/health, browser, false, 200, 1",
            "192.0.2.1, /api/health, ELB-HealthChecker/2.0, false, 200, 1",
            "10.0.1.5, /api/personas, ELB-HealthChecker/2.0, false, 200, 1"
    })
    void skipsOnlySuccessfulAlbHealthChecks(String peer, String path, String agent,
            boolean forwarded, int status, int count) throws Exception {
        var request = new MockHttpServletRequest("GET", path);
        request.setRemoteAddr(peer);
        request.addHeader("User-Agent", agent);
        if (forwarded) {
            request.addHeader("X-Forwarded-For", "203.0.113.9");
        }
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> response.setStatus(status));
        assertThat(events.list).hasSize(count);
    }

    @Test
    void replacesInvalidCookieAndReusesVisitorAcrossLogin() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/personas");
        request.setCookies(new jakarta.servlet.http.Cookie("maju_visitor", "forged"));
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> response.setStatus(401));
        var cookie = response.getCookie("maju_visitor");
        assertThat(cookie).isNotNull();
        assertThat(java.util.UUID.fromString(cookie.getValue()).version()).isEqualTo(4);
        assertThat(cookie.getSecure()).isTrue();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getAttribute("SameSite")).isEqualTo("Lax");
        assertThat(cookie.getPath()).isEqualTo("/api");
        assertThat(cookie.getMaxAge()).isEqualTo(2592000);
        assertThat(events.list.getFirst().getMDCPropertyMap()).containsEntry("visitorId", cookie.getValue())
                .containsEntry("memberId", "anonymous").containsEntry("device", "Unknown");
        var next = new MockHttpServletRequest("GET", "/api/personas");
        next.setCookies(cookie);
        var nextResponse = new MockHttpServletResponse();
        filter.doFilter(next, nextResponse, (req, res) -> LoggingContext.identify("15"));
        assertThat(nextResponse.getCookies()).isEmpty();
        assertThat(events.list.getLast().getMDCPropertyMap()).containsEntry("visitorId", cookie.getValue())
                .containsEntry("memberId", "15");
        assertThat(MDC.get("visitorId")).isNull();
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "Windows NT 10.0 Chrome/130 Safari/537 Edg/130, Desktop, Windows, Edge",
            "Linux Android 14 Chrome/130 Mobile SamsungBrowser/26, Mobile, Android, SamsungInternet",
            "iPhone OS 18 Version/18 Mobile Safari/604, Mobile, iOS, Safari",
            "iPad CriOS/130 Mobile Safari/604, Tablet, iOS, Chrome",
            "Linux Android 13 Chrome/130 Safari/537, Tablet, Android, Chrome",
            "Macintosh Mac OS X Firefox/130, Desktop, macOS, Firefox",
            "untrusted, Unknown, Unknown, Unknown"
    })
    void logsClientCategories(String ua, String device, String os, String browser) throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/personas");
        request.addHeader("User-Agent", ua);
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {});
        assertThat(events.list.getFirst().getMDCPropertyMap()).containsEntry("device", device)
                .containsEntry("os", os).containsEntry("browser", browser);
    }

    @Test
    void noCookieOnHealthOrPreflight() throws Exception {
        for (var request : java.util.List.of(new MockHttpServletRequest("GET", "/api/health"),
                new MockHttpServletRequest("OPTIONS", "/api/personas"))) {
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> {});
            assertThat(response.getCookies()).isEmpty();
        }
    }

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
