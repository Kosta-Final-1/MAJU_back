package web.mvc.maju_back.subscription.mail;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import web.mvc.maju_back.common.mail.MailDeliveryException;

class PaymentMailListenerTest {

    private final PaymentCompletedMail mail = mock(PaymentCompletedMail.class);
    private final PaymentCompletedEvent event = new PaymentCompletedEvent(
            "member@example.com", "마주", "월간구독", 5, 9900L, "sub-1-100", Instant.now(), Instant.now());
    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    private TransactionTemplate transaction;

    @BeforeEach
    void setUp() {
        context.registerBean(PaymentCompletedMail.class, () -> mail);
        context.register(TransactionConfig.class, MailExecutorConfig.class, PaymentMailListener.class);
        context.refresh();
        transaction = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    }

    @AfterEach
    void tearDown() {
        context.close();
    }

    @Test
    void sendsAfterCommit() {
        transaction.executeWithoutResult(status -> context.publishEvent(event));

        verify(mail, timeout(1000)).send(event);
    }

    @Test
    void doesNotSendOnRollback() {
        transaction.executeWithoutResult(status -> {
            context.publishEvent(event);
            status.setRollbackOnly();
        });

        verify(mail, after(300).never()).send(event);
    }

    @Test
    void sendFailureDoesNotReachCaller() {
        doThrow(new MailDeliveryException()).when(mail).send(event);

        assertThatCode(() -> transaction.executeWithoutResult(status -> context.publishEvent(event)))
                .doesNotThrowAnyException();
        verify(mail, timeout(1000)).send(event);
    }

    //DB 없이 커밋·롤백만 흉내 냄
    @EnableTransactionManagement
    static class TransactionConfig {
        @Bean
        PlatformTransactionManager transactionManager() {
            return new AbstractPlatformTransactionManager() {
                @Override
                protected Object doGetTransaction() {
                    return new Object();
                }

                @Override
                protected void doBegin(Object transaction, TransactionDefinition definition) {
                }

                @Override
                protected void doCommit(DefaultTransactionStatus status) {
                }

                @Override
                protected void doRollback(DefaultTransactionStatus status) {
                }
            };
        }
    }
}
