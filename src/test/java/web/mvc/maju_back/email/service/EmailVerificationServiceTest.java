package web.mvc.maju_back.email.service;

import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import web.mvc.maju_back.common.mail.MailDeliveryException;
import web.mvc.maju_back.common.mail.MailService;
import web.mvc.maju_back.email.support.VerificationCodeGenerator;
import web.mvc.maju_back.email.exception.EmailVerificationException;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailVerificationServiceTest {
    private static final String EMAIL = "user@example.com";
    private final EmailVerificationRepository store = mock(EmailVerificationRepository.class);
    private final SignupVerificationMail mail = mock(SignupVerificationMail.class);
    private final AtomicLong nanos = new AtomicLong();
    private final EmailVerificationService service = new EmailVerificationService(store, mail,
            new VerificationCodeGenerator(Base64.getEncoder().encodeToString(new byte[32])), nanos::get);

    @Test
    void deliveryFailureCancelsOnlyThisIssue() {
        when(store.tryIssue(eq(EMAIL), eq("ip"), any(), anyString())).thenReturn(Duration.ZERO);
        doThrow(new MailDeliveryException()).when(mail).send(eq(EMAIL), anyString());
        assertThatThrownBy(() -> service.issue(" USER@example.com ", "ip")).hasMessage("VERIFICATION_UNAVAILABLE");
        var id = ArgumentCaptor.forClass(UUID.class);
        verify(store).tryIssue(eq(EMAIL), eq("ip"), id.capture(), matches("[0-9a-f]{64}"));
        verify(mail).send(eq(EMAIL), matches("[0-9]{6}"));
        verify(store).cancelIssue(EMAIL, id.getValue());
    }

    @Test
    void cooldownReturnsRemainingSecondsWithoutSending() {
        when(store.tryIssue(eq(EMAIL), eq("ip"), any(), anyString())).thenReturn(Duration.ofSeconds(42));
        assertThatThrownBy(() -> service.issue(EMAIL, "ip"))
                .isInstanceOfSatisfying(EmailVerificationException.class, e -> {
                    assertThat(e.reason().name()).isEqualTo("VERIFICATION_RATE_LIMITED");
                    assertThat(e.retryAfter()).isEqualTo(Duration.ofSeconds(42));
                });
        verifyNoInteractions(mail);
    }

    @Test
    void missingKeyAndBadInputNeverReachRedis() {
        var unconfigured = new EmailVerificationService(store, mail, new VerificationCodeGenerator(""));
        assertThatThrownBy(() -> unconfigured.issue(EMAIL, "ip")).hasMessage("VERIFICATION_UNAVAILABLE");
        assertThatThrownBy(() -> service.confirm(EMAIL, UUID.randomUUID(), "123")).hasMessage("INVALID_VERIFICATION_CODE");
        assertThatThrownBy(() -> service.consume(EMAIL, "")).hasMessage("INVALID_VERIFICATION_TOKEN");
        verifyNoInteractions(store, mail);
    }

    @Test
    void malformedKeysBlockIssuanceWithoutBlockingStartup() {
        for (String key : new String[]{"not-base64!", "YWJj"}) {
            var invalid = new EmailVerificationService(store, mail, new VerificationCodeGenerator(key));
            assertThatThrownBy(() -> invalid.issue(EMAIL, "ip")).hasMessage("VERIFICATION_UNAVAILABLE");
        }
        verifyNoInteractions(store, mail);
    }

    @ParameterizedTest
    @CsvSource({"0,300,60", "17000,283,43", "59999,241,1", "60000,240,0", "61000,239,0", "299999,1,0"})
    void returnsTimersWithoutReadingRedisAfterSend(long delayMillis, long expiresIn, long resendAfter) {
        when(store.tryIssue(eq(EMAIL), eq("ip"), any(), anyString())).thenReturn(Duration.ZERO);
        simulateDelivery(Duration.ofMillis(delayMillis));

        var issued = service.issue(EMAIL, "ip");

        assertThat(issued.expiresInSeconds()).isEqualTo(expiresIn);
        assertThat(issued.resendAfterSeconds()).isEqualTo(resendAfter);
        verify(store).tryIssue(eq(EMAIL), eq("ip"), eq(issued.verificationId()), anyString());
        verifyNoMoreInteractions(store);
    }

    private void simulateDelivery(Duration delay) {
        doAnswer(call -> {
            nanos.addAndGet(delay.toNanos());
            return null;
        }).when(mail).send(eq(EMAIL), anyString());
    }

    @Test
    void expiredDuringDeliveryDoesNotReturnFreshTimers() {
        simulateDelivery(Duration.ofMinutes(5));
        when(store.tryIssue(eq(EMAIL), eq("ip"), any(), anyString())).thenReturn(Duration.ZERO);
        assertThatThrownBy(() -> service.issue(EMAIL, "ip")).hasMessage("VERIFICATION_EXPIRED");
        verify(mail).send(eq(EMAIL), anyString());
    }

    @Test
    void redisFailureStopsSending() {
        when(store.tryIssue(anyString(), anyString(), any(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("unavailable"));
        assertThatThrownBy(() -> service.issue(EMAIL, "ip")).hasMessage("VERIFICATION_UNAVAILABLE");
        verifyNoInteractions(mail);
    }

    @Test
    void paymentNoticeEscapesTextWithoutVerification() {
        MailService sender = mock(MailService.class, CALLS_REAL_METHODS);
        sender.sendNotice(EMAIL, "결제 완료", "상품 <A>", "9,900원", "감사합니다.");
        verify(sender).sendHtml(eq(EMAIL), eq("[MAJU] 결제 완료"), contains("상품 &lt;A&gt;"));
        verifyNoInteractions(store, mail);
    }
}
