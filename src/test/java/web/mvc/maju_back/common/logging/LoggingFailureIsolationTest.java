package web.mvc.maju_back.common.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.core.AppenderBase;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;
import web.mvc.maju_back.chat.ai.ChatReplyGenerator;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatReplyJob;
import web.mvc.maju_back.chat.service.ChatReplyService;
import web.mvc.maju_back.common.logging.aspect.TaskLoggingAspect;
import web.mvc.maju_back.persona.analysis.ai.KakaoAnalysisClient;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.exception.AnalysisBusyException;
import web.mvc.maju_back.persona.analysis.service.KakaoAnalysisJobStateService;
import web.mvc.maju_back.persona.analysis.service.KakaoAnalysisServiceImpl;
import web.mvc.maju_back.persona.analysis.service.KakaoAnalysisWorker;

class LoggingFailureIsolationTest {
    private final KakaoAnalysisJobStateService state = mock(KakaoAnalysisJobStateService.class);
    private Logger logger;
    private Level previous;
    private int attempts;
    private Throwable loggedFailure;
    // Logback의 doAppend 예외 처리를 그대로 거쳐 저장 단계의 실패를 재현한다.
    private final AppenderBase<ILoggingEvent> broken = new AppenderBase<>() {
        @Override
        protected void append(ILoggingEvent event) {
            attempts++;
            if (event.getLevel() == Level.ERROR && event.getThrowableProxy() instanceof ThrowableProxy proxy) {
                loggedFailure = proxy.getThrowable();
            }
            throw new IllegalStateException("storage unavailable");
        }
    };

    private void failLogging(Class<?> target) {
        logger = (Logger) LoggerFactory.getLogger(target);
        previous = logger.getLevel();
        logger.setLevel(Level.INFO);
        broken.setContext(logger.getLoggerContext());
        broken.start();
        logger.addAppender(broken);
    }

    @AfterEach
    void restoreLogger() {
        if (logger != null) {
            logger.detachAppender(broken);
            broken.stop();
            logger.setLevel(previous);
            assertThat(attempts).isPositive();
        }
    }

    @Test
    void completedAnalysisIsNotMarkedFailed() {
        var ai = mock(KakaoAnalysisClient.class);
        var result = new KakaoAnalysisResult(List.of(), List.of(), "ok", List.of());
        when(ai.analyze("speaker", List.of())).thenAnswer(call -> {
            assertThat(MDC.get("jobId")).isEqualTo("1");
            return result;
        });
        failLogging(KakaoAnalysisWorker.class);
        var factory = new AspectJProxyFactory(new KakaoAnalysisWorker(ai, state));
        factory.addAspect(new TaskLoggingAspect());
        KakaoAnalysisWorker worker = factory.getProxy();
        worker.run(1L, "speaker", List.of());
        assertThat(MDC.get("jobId")).isNull();
        verify(state).markCompleted(1L, result);
        verify(state, never()).markFailed(1L);
    }

    @Test
    void analysisErrorIsLoggedEvenWhenMarkFailedThrows() {
        var ai = mock(KakaoAnalysisClient.class);
        var analysisError = new IllegalArgumentException("analysis failed");
        var stateError = new IllegalStateException("state update failed");
        when(ai.analyze("speaker", List.of())).thenThrow(analysisError);
        doThrow(stateError).when(state).markFailed(1L);
        failLogging(KakaoAnalysisWorker.class);

        var worker = new KakaoAnalysisWorker(ai, state);
        assertThat(assertThrows(IllegalStateException.class,
                () -> worker.run(1L, "speaker", List.of()))).isSameAs(stateError);
        assertThat(loggedFailure).isSameAs(analysisError);
    }

    @Test
    void realAnalysisFailureStillMarksFailed() {
        var ai = mock(KakaoAnalysisClient.class);
        when(ai.analyze("speaker", List.of())).thenThrow(new IllegalArgumentException());
        failLogging(KakaoAnalysisWorker.class);
        new KakaoAnalysisWorker(ai, state).run(1L, "speaker", List.of());
        verify(ai).analyze("speaker", List.of());
        verify(state).markFailed(1L);
    }

    @Test
    void acceptedAndRejectedTasksKeepTheirOriginalOutcome() {
        var pool = mock(ThreadPoolTaskExecutor.class);
        var service = new KakaoAnalysisServiceImpl(null, null, state, mock(KakaoAnalysisWorker.class), pool);
        failLogging(KakaoAnalysisServiceImpl.class);
        ReflectionTestUtils.invokeMethod(service, "startAnalysis", 1L, "speaker", List.of());
        verify(pool).execute(any(Runnable.class));
        verify(state, never()).markFailed(1L);
        doThrow(new TaskRejectedException("full")).when(pool).execute(any(Runnable.class));
        assertThrows(AnalysisBusyException.class, () ->
                ReflectionTestUtils.invokeMethod(service, "startAnalysis", 2L, "speaker", List.of()));
        verify(state).markFailed(2L);
    }

    @Test
    void savedReplyIsReturned() {
        var transaction = mock(TransactionTemplate.class);
        var saved = Optional.of(mock(ChatLastMessageResponse.class));
        when(transaction.execute(any())).thenAnswer(invocation -> saved);
        var service = new ChatReplyService(mock(ChatReplyGenerator.class), null, null, transaction);
        failLogging(ChatReplyService.class);
        assertThat(service.reply(mock(ChatReplyJob.class))).isSameAs(saved);
    }

    @Test
    void schedulerPreservesReturnValueAndOriginalException() throws Throwable {
        var task = mock(ProceedingJoinPoint.class);
        var failure = new IllegalArgumentException("task failed");
        when(task.getSignature()).thenReturn(mock(Signature.class));
        when(task.proceed()).thenReturn("done").thenThrow(failure);
        failLogging(TaskLoggingAspect.class);
        var aspect = new TaskLoggingAspect();
        assertThat(aspect.run(task)).isEqualTo("done");
        assertThat(assertThrows(IllegalArgumentException.class, () -> aspect.run(task))).isSameAs(failure);
    }
}
