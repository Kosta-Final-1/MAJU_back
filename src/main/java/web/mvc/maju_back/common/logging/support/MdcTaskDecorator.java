package web.mvc.maju_back.common.logging.support;

import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

public class MdcTaskDecorator implements TaskDecorator {
    @Override
    public Runnable decorate(Runnable task) {
        String trace = MDC.get("traceId");
        String member = MDC.get("memberId");
        return () -> {
            try (var scope = new LoggingContext()) {
                String taskTrace = trace == null ? MDC.get("traceId") : trace;
                MDC.clear();
                MDC.put("traceId", taskTrace);
                MDC.put("memberId", member == null ? "anonymous" : member);
                MDC.put("type", "ANALYSIS");
                task.run();
            }
        };
    }
}
