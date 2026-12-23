package web.mvc.maju_back.subscription.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import web.mvc.maju_back.common.mail.MailService;

class PaymentCompletedMailTest {

    private final MailService mailService = mock(MailService.class);

    @Test
    void sendsReceiptInKoreanTimeWithEscapedValues() {
        new PaymentCompletedMail(mailService).send(new PaymentCompletedEvent(
                "member@example.com", "<b>마주", "월간구독", 5, 9900L, "sub-1-100",
                Instant.parse("2026-12-23T05:00:00Z"), Instant.parse("2027-01-23T15:00:00Z")));

        var html = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendHtml(eq("member@example.com"),
                eq("[MAJU] 월간구독 결제 완료. 다음 결제일 2027.01.24"), html.capture());
        assertThat(html.getValue())
                .contains("9,900원", "sub-1-100", "2026.12.23 14:00", "2027.01.24", "&lt;b&gt;")
                .doesNotContain("<b>");
    }
}
