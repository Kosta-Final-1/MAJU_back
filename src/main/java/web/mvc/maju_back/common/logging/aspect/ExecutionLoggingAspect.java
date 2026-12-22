package web.mvc.maju_back.common.logging.aspect;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;

import lombok.extern.slf4j.Slf4j;
import web.mvc.maju_back.chat.client.EmbeddingClient;
import web.mvc.maju_back.common.logging.config.LoggingProperties;
import web.mvc.maju_back.persona.analysis.ai.SpringAiKakaoAnalysisClient;

@Slf4j
@Aspect
@Component
@Order(100)
@EnableConfigurationProperties(LoggingProperties.class)
public class ExecutionLoggingAspect {
    private final LoggingProperties thresholds;
    private final LongSupplier clock;
    private final ThreadLocal<Frame> current = new ThreadLocal<>();

    @Autowired
    public ExecutionLoggingAspect(LoggingProperties thresholds) {
        this(thresholds, System::nanoTime);
    }

    ExecutionLoggingAspect(LoggingProperties thresholds, LongSupplier clock) {
        this.thresholds = thresholds;
        this.clock = clock;
    }

    @Pointcut("execution(public * web.mvc.maju_back..*(..))"
            + " && @within(org.springframework.stereotype.Service)" // 서비스 어노테이션인지 확인
            + " && !within(web.mvc.maju_back.common.logging..*)") // logging 쪽은 제외
    //서비스 로그 수집 대상 지정
    private void serviceLayer() {}

    @Pointcut("execution(public * web.mvc.maju_back..ai.SpringAi*.*(..))"
            + " || execution(public * web.mvc.maju_back.chat.client.EmbeddingClient.*(..))")
    //	외부 AI 및 임베딩 호출 대상 지정
    private void externalClient() {}

    @Around("serviceLayer() || externalClient()")
    //	지정된 대상의 실행 시간 측정 및 로그 기록
    public Object measure(ProceedingJoinPoint joinPoint) throws Throwable {
        Frame parent = current.get();
        Frame frame = new Frame();
        current.set(frame);
        long start = clock.getAsLong();
        Throwable failure = null;
        try {
            return joinPoint.proceed(); // 실제 서비스 코드 실행
        } catch (Throwable thrown) {
            failure = thrown;
            throw thrown;
        } finally {
            long elapsed = clock.getAsLong() - start;
            if (parent == null) {
                current.remove();
            } else {
                current.set(parent);
                // 직계 하위 호출만 더해 손자 호출이 이중 차감되지 않게 한다.
                parent.children += elapsed;
            }
            try {
                write(joinPoint, elapsed, elapsed - frame.children, failure);
            } catch (RuntimeException ignored) {
                // 계측 실패로 기존 반환값이나 비즈니스 예외를 바꾸지 않는다.
            }
        }
    }

    private void write(ProceedingJoinPoint point, long elapsed, long self, Throwable failure) {
        Class<?> target = ClassUtils.getUserClass(point.getTarget());
        boolean slow = Duration.ofNanos(self).compareTo(threshold(target)) >= 0;
        if (!slow && !log.isDebugEnabled()) {
            return;
        }

        String oldType = MDC.get("type");
        String oldDuration = MDC.get("duration");
        try {
            MDC.put("type", "SERVICE");
            MDC.put("duration", Long.toString(TimeUnit.NANOSECONDS.toMillis(elapsed)));
            var event = slow ? log.atWarn() : log.atDebug();
            String outcome = slow ? " | SLOW_EXECUTION" : "";
            if (failure != null) {
                outcome += " | EXCEPTION " + failure.getClass().getSimpleName();
            }
            event.log("{}.{}{} | selfDuration={}ms", target.getSimpleName(), point.getSignature().getName(),
                    outcome, TimeUnit.NANOSECONDS.toMillis(self));
        } finally {
            restore("type", oldType);
            restore("duration", oldDuration);
        }
    }

    private Duration threshold(Class<?> target) {
        String pkg = target.getPackageName();
        if (EmbeddingClient.class.isAssignableFrom(target)) {
            return thresholds.embedding();
        }
        if (SpringAiKakaoAnalysisClient.class.isAssignableFrom(target)) {
            return thresholds.analysis();
        }
        if (pkg.endsWith(".ai")) {
            return thresholds.ai();
        }
        if (pkg.startsWith("web.mvc.maju_back.auth.") || pkg.equals("web.mvc.maju_back.security")) {
            return thresholds.auth();
        }
        return thresholds.general();
    }

    private static void restore(String key, String previous) {
        if (previous == null) {
            MDC.remove(key);
        } else {
            MDC.put(key, previous);
        }
    }

    private static class Frame {
        long children;
    }
}
