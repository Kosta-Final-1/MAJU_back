package web.mvc.maju_back.common.mail;

import org.junit.jupiter.api.Test;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import web.mvc.maju_back.email.support.VerificationCodeGenerator;
import web.mvc.maju_back.email.exception.EmailVerificationException;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;
import web.mvc.maju_back.email.service.EmailVerificationService;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import web.mvc.maju_back.email.service.SignupVerificationMail;

class GmailDeliverySmokeTest {
    @Test
    @EnabledIfEnvironmentVariable(named = "MAJU_SEND_SELF_TEST", matches = "true")
    void sendOneSampleToSender() {
        String address = System.getenv("SPRING_MAIL_USERNAME");
        new SignupVerificationMail(sender(address)).send(address, "012345");
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "MAJU_VERIFY_SELF_TEST", matches = "true")
    @EnabledIfEnvironmentVariable(named = "MAJU_TEST_REDIS_PORT", matches = "[0-9]+")
    void verifyOneRealEmail() {
        String address = System.getenv("SPRING_MAIL_USERNAME");
        var smtp = sender(address);
        var sentCode = new AtomicReference<String>();
        var mail = new SignupVerificationMail((to, subject, html) -> {
            var matcher = Pattern.compile(">([0-9]{6})<").matcher(html);
            assertThat(matcher.find()).isTrue();
            assertThat(to.equalsIgnoreCase(address)).isTrue();
            smtp.sendHtml(to, subject, html);
            sentCode.set(matcher.group(1));
        });
        var factory = new LettuceConnectionFactory("127.0.0.1",
                Integer.parseInt(System.getenv("MAJU_TEST_REDIS_PORT")));
        factory.afterPropertiesSet();
        try {
            var store = new EmailVerificationRepository(new StringRedisTemplate(factory));
            var verification = new EmailVerificationService(store, mail,
                    new VerificationCodeGenerator(System.getenv("APP_EMAIL_VERIFICATION_HMAC_KEY")));
            var issued = verification.issue(address, "127.0.0.1");
            String code = sentCode.getAndSet(null);
            String wrong = "000000".equals(code) ? "111111" : "000000";
            assertThatThrownBy(() -> verification.confirm(address, issued.verificationId(), wrong))
                    .isInstanceOf(EmailVerificationException.class).hasMessage("INVALID_VERIFICATION_CODE");
            var result = verification.confirm(address, issued.verificationId(), code);
            assertThat(result.expiresInSeconds()).isEqualTo(1800);
            assertThatThrownBy(() -> verification.confirm(address, issued.verificationId(), code)).hasMessage("VERIFICATION_EXPIRED");
            verification.consume(address, result.verificationToken());
            assertThatThrownBy(() -> verification.consume(address, result.verificationToken()))
                    .hasMessage("VERIFICATION_TOKEN_EXPIRED");
        } finally {
            factory.destroy();
        }
    }

    private MailService sender(String address) {
        var smtp = new JavaMailSenderImpl();
        smtp.setHost("smtp.gmail.com");
        smtp.setPort(587);
        smtp.setUsername(address);
        smtp.setPassword(System.getenv("SPRING_MAIL_PASSWORD"));
        var props = smtp.getJavaMailProperties();
        props.setProperty("mail.smtp.auth", "true");
        props.setProperty("mail.smtp.starttls.enable", "true");
        props.setProperty("mail.smtp.starttls.required", "true");
        props.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        for (String key : new String[]{"connectiontimeout", "timeout", "writetimeout"}) {
            props.setProperty("mail.smtp." + key, "10000");
        }
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("smtp", smtp);
        return new SmtpMailService(beans.getBeanProvider(JavaMailSender.class), address);
    }
}
