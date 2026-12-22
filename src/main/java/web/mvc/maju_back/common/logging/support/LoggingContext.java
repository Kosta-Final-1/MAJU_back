package web.mvc.maju_back.common.logging.support;

import java.util.Map;
import java.util.UUID;

import org.slf4j.MDC;

public final class LoggingContext implements AutoCloseable {
    private final Map<String, String> previous;

    public LoggingContext() {
        previous = MDC.getCopyOfContextMap();
        MDC.remove("errorCode");
        MDC.remove("jobId");
        MDC.remove("duration");
        MDC.remove("type");
        MDC.put("traceId", UUID.randomUUID().toString());
        MDC.put("memberId", "anonymous");
    }

    /** HTTP 요청 밖에서 서비스를 직접 호출할 때는 회원 정보를 남기지 않는다. */
    public static void identify(String memberId) {
        if (MDC.get("traceId") != null && RequestLogExtractor.validId(memberId)) {
            MDC.put("memberId", memberId);
        }
    }

    @Override
    public void close() {
        if (previous == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(previous);
        }
    }
}
