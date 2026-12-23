package web.mvc.maju_back.common.mail;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import web.mvc.maju_back.email.service.SignupVerificationMail;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmtpMailServiceTest {

    private final DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
    private final SignupVerificationMail mail = new SignupVerificationMail(
            new SmtpMailService(beans.getBeanProvider(JavaMailSender.class), "maju@example.com"));

    private void configureSender() {
        beans.registerSingleton("sender", sender);
        when(sender.createMimeMessage()).thenReturn(message);
    }

    @Test
    void sendsHtmlPreservingLeadingZeros() throws Exception {
        configureSender();
        mail.send("member@example.com", "012345");
        verify(sender).send(message);
        message.saveChanges();
        assertThat(message.getFrom()[0].toString()).isEqualTo("maju@example.com");
        assertThat(message.getAllRecipients()).hasSize(1);
        assertThat(message.getAllRecipients()[0].toString()).isEqualTo("member@example.com");
        assertThat(message.getSubject()).contains("회원가입");
        assertThat(message.isMimeType("text/html")).isTrue();
        assertThat((String) message.getContent()).contains("012345", "5분");
    }

    @Test
    void missingConfigurationFailsOnSend() {
        assertThatThrownBy(() -> mail.send("member@example.com", "012345"))
                .isInstanceOf(MailDeliveryException.class);
    }

    @Test
    void hidesSmtpDetails() {
        configureSender();
        doThrow(new MailSendException("012345")).when(sender).send(message);
        assertThatThrownBy(() -> mail.send("member@example.com", "012345"))
                .isInstanceOf(MailDeliveryException.class).hasMessageNotContaining("012345");
    }

    @Test
    void rejectsInvalidCodeBeforeSending() {
        configureSender();
        assertThatThrownBy(() -> mail.send("member@example.com", "<html>"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(sender);
    }
}
