package web.mvc.maju_back.common.mail;

import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class SmtpMailService implements MailService {

    private final ObjectProvider<JavaMailSender> senders;
    private final String from;

    public SmtpMailService(ObjectProvider<JavaMailSender> senders,
                           @Value("${app.mail.from:${spring.mail.username:}}") String from) {
        this.senders = senders;
        this.from = from;
    }

    @Override
    public void sendHtml(String recipient, String subject, String html) {
        JavaMailSender sender = senders.getIfAvailable();
        if (sender == null || from.isBlank()) {
            log.warn("SMTP configuration missing senderConfigured={} fromConfigured={}", sender != null, !from.isBlank());
            throw new MailDeliveryException();
        }
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(from);
            helper.setTo(recipient);
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.send(message);
        } catch (MessagingException | MailException failure) {
            // SMTP 예외에는 수신 주소나 메시지 내용이 포함될 수 있다.
            log.warn("SMTP delivery failed errorType={}", failure.getClass().getSimpleName());
            throw new MailDeliveryException();
        }
    }
}
