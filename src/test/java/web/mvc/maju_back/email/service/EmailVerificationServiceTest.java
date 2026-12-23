package web.mvc.maju_back.email.service;

import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;
import web.mvc.maju_back.common.mail.MailDeliveryException;
import web.mvc.maju_back.common.mail.MailService;
import web.mvc.maju_back.email.exception.EmailVerificationException;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailVerificationServiceTest {
    private static final String EMAIL = "user@example.com";
    private final EmailVerificationRepository store = mock(EmailVerificationRepository.class);
    private final SignupVerificationMail mail = mock(SignupVerificationMail.class);
    private final EmailVerificationService service = new EmailVerificationService(store, mail,
            Base64.getEncoder().encodeToString(new byte[32]));

    @Test
    void deliveryFailureCancelsOnlyThisIssue() {
        when(store.tryIssue(eq(EMAIL), any(), anyString())).thenReturn(Duration.ZERO);
        doThrow(new MailDeliveryException()).when(mail).send(eq(EMAIL), anyString());
        assertThatThrownBy(() -> service.issue(" USER@example.com ")).hasMessage("VERIFICATION_UNAVAILABLE");
        var id = ArgumentCaptor.forClass(UUID.class);
        verify(store).tryIssue(eq(EMAIL), id.capture(), matches("[0-9a-f]{64}"));
        verify(mail).send(eq(EMAIL), matches("[0-9]{6}"));
        verify(store).cancelIssue(EMAIL, id.getValue());
    }

    @Test
    void cooldownReturnsRemainingSecondsWithoutSending() {
        when(store.tryIssue(eq(EMAIL), any(), anyString())).thenReturn(Duration.ofSeconds(42));
        assertThatThrownBy(() -> service.issue(EMAIL))
                .isInstanceOfSatisfying(EmailVerificationException.class, e -> {
                    assertThat(e.reason().name()).isEqualTo("VERIFICATION_RATE_LIMITED");
                    assertThat(e.retryAfter()).isEqualTo(Duration.ofSeconds(42));
                });
        verifyNoInteractions(mail);
    }

    @Test
    void missingKeyAndBadInputNeverReachRedis() {
        var unconfigured = new EmailVerificationService(store, mail, "");
        assertThatThrownBy(() -> unconfigured.issue(EMAIL)).hasMessage("VERIFICATION_UNAVAILABLE");
        assertThatThrownBy(() -> service.confirm(EMAIL, "123")).hasMessage("INVALID_VERIFICATION_CODE");
        assertThatThrownBy(() -> service.consume(EMAIL, "")).hasMessage("INVALID_VERIFICATION_TOKEN");
        verifyNoInteractions(store, mail);
    }

    @Test
    void malformedKeysBlockIssuanceWithoutBlockingStartup() {
        for (String key : new String[]{"not-base64!", "YWJj"}) {
            var invalid = new EmailVerificationService(store, mail, key);
            assertThatThrownBy(() -> invalid.issue(EMAIL)).hasMessage("VERIFICATION_UNAVAILABLE");
        }
        verifyNoInteractions(store, mail);
    }

    @Test
    void expiredDuringDeliveryDoesNotReturnFreshTimers() {
        when(store.tryIssue(eq(EMAIL), any(), anyString())).thenReturn(Duration.ZERO);
        assertThatThrownBy(() -> service.issue(EMAIL)).hasMessage("VERIFICATION_EXPIRED");
        verify(mail).send(eq(EMAIL), anyString());
    }

    @Test
    void redisFailureStopsSending() {
        when(store.tryIssue(anyString(), any(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("unavailable"));
        assertThatThrownBy(() -> service.issue(EMAIL)).hasMessage("VERIFICATION_UNAVAILABLE");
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
