package web.mvc.maju_back.common.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import web.mvc.maju_back.common.logging.support.LoggingContext;
import web.mvc.maju_back.common.logging.support.MdcTaskDecorator;
import web.mvc.maju_back.persona.analysis.config.AnalysisExecutorConfig;

class MdcTaskDecoratorTest {
    @Test
    void actualAnalysisPoolDoesNotReuseThePreviousIdentity() throws Exception {
        var pool = new AnalysisExecutorConfig().analysisExecutor();
        pool.setCorePoolSize(1);
        pool.setMaxPoolSize(1);
        pool.initialize();
        try {
            try (var request = new LoggingContext()) {
                LoggingContext.identify("19");
                var snapshot = pool.submit(MDC::getCopyOfContextMap).get();
                assertThat(snapshot).containsEntry("memberId", "19")
                        .containsEntry("traceId", MDC.get("traceId")).containsEntry("type", "ANALYSIS");
            }
            assertThat(pool.submit(MDC::getCopyOfContextMap).get()).containsEntry("memberId", "anonymous");
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void transfersOnlyIdentityAndRestoresWorkerEvenOnFailure() {
        Runnable task;
        try (var request = new LoggingContext()) {
            String trace = MDC.get("traceId");
            LoggingContext.identify("123");
            MDC.put("duration", "99");
            task = new MdcTaskDecorator().decorate(() -> {
                assertThat(MDC.get("traceId")).isEqualTo(trace);
                assertThat(MDC.get("memberId")).isEqualTo("123");
                assertThat(MDC.get("duration")).isNull();
                assertThat(MDC.get("other")).isNull();
                throw new IllegalStateException();
            });
        }
        try (var worker = new LoggingContext()) {
            String previous = MDC.get("traceId");
            MDC.put("other", "worker");
            assertThrows(IllegalStateException.class, task::run);
            assertThat(MDC.get("other")).isEqualTo("worker");
            assertThat(MDC.get("traceId")).isEqualTo(previous);
            assertThat(MDC.get("memberId")).isEqualTo("anonymous");
        }
    }
}
