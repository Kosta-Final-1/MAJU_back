package web.mvc.maju_back.common.logging.aspect;

import java.util.concurrent.TimeUnit;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import web.mvc.maju_back.common.logging.support.LoggingContext;

@Slf4j
@Aspect
@Component
public class TaskLoggingAspect {
    @Around("(within(web.mvc.maju_back..*) && @annotation(org.springframework.scheduling.annotation.Scheduled))"
            + " || execution(* web.mvc.maju_back.persona.analysis.service.KakaoAnalysisRecovery.failUnfinishedJobs())")
    public Object run(ProceedingJoinPoint task) throws Throwable {
        try (var context = new LoggingContext()) {
            MDC.remove("memberId");
            MDC.put("type", "SCHEDULER");
            return measure(task);
        }
    }

    @Around("execution(* web.mvc.maju_back.persona.analysis.service.KakaoAnalysisWorker.run(..)) && args(jobId,..)")
    public Object analysis(ProceedingJoinPoint task, Long jobId) throws Throwable {
        // 실행기의 traceId와 memberId를 유지하고 이 작업에만 jobId를 연결한다.
        try (var job = MDC.putCloseable("jobId", jobId.toString())) {
            return measure(task);
        }
    }

    private Object measure(ProceedingJoinPoint task) throws Throwable {
        long start = System.nanoTime();
        Throwable failure = null;
        try {
            return task.proceed();
        } catch (Throwable thrown) {
            failure = thrown;
            throw thrown;
        } finally {
            try (var duration = MDC.putCloseable("duration",
                    Long.toString(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)))) {
                String name = task.getSignature().toShortString();
                if (failure == null) {
                    log.info("작업 종료 {}", name);
                } else {
                    log.error("작업 실패 {}", name, failure);
                }
            } catch (RuntimeException ignored) {
                // 작업의 반환값과 원래 예외를 보존한다.
            }
        }
    }
}
