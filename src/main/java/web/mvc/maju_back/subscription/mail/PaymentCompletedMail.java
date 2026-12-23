package web.mvc.maju_back.subscription.mail;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.common.mail.MailService;

@Service
@RequiredArgsConstructor
public class PaymentCompletedMail {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd").withZone(KST);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm").withZone(KST);

    private final MailService mailService;

    public void send(PaymentCompletedEvent event) {
        String nextBillingDate = DATE.format(event.nextBillingAt());
        String subject = "[MAJU] %s 결제 완료. 다음 결제일 %s".formatted(event.productName(), nextBillingDate);

        String html = """
                <div lang="ko" style="max-width:480px;margin:0 auto;font-family:sans-serif;color:#232333">
                  <h3>MAJU</h3>
                  <h2>결제가 완료되었습니다</h2>
                  <table width="100%%" cellpadding="6">%s</table>
                  <h4 style="border-top:1px solid #ddd;padding-top:16px">결제 상세</h4>
                  <table width="100%%" cellpadding="6">%s</table>
                  <h4 style="border-top:1px solid #ddd;padding-top:16px">구독 상품</h4>
                  <table width="100%%" cellpadding="6">%s</table>
                  <p style="font-size:12px;color:#888">이 메일은 발신 전용입니다.</p>
                </div>
                """.formatted(
                row("고객명", event.nickname())
                        + row("주문번호", event.orderId())
                        + row("결제일시", DATE_TIME.format(event.approvedAt())),
                row("결제금액", String.format(Locale.KOREA, "%,d원", event.amount()))
                        + row("결제수단", "카드 자동결제"),
                row("상품명", event.productName())
                        + row("페르소나", event.personaLimit() + "개")
                        + row("다음 결제일", nextBillingDate));

        mailService.sendHtml(event.email(), subject, html);
    }

    private String row(String label, String value) {
        return "<tr><td style=\"color:#888\">%s</td><td align=\"right\">%s</td></tr>"
                .formatted(label, HtmlUtils.htmlEscape(value));
    }
}
