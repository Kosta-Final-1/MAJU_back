package web.mvc.maju_back.subscription.mail;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentMailListener {

    private final PaymentCompletedMail paymentCompletedMail;

    @Async("mailExecutor")
    @TransactionalEventListener //기본값이 커밋 뒤 실행
    public void onPaymentCompleted(PaymentCompletedEvent event) {
        try {
            paymentCompletedMail.send(event);
        } catch (RuntimeException e) {
            //이메일 주소는 로그에 남기지 않음
            log.warn("결제 완료 메일 발송 실패 orderId={} errorType={}",
                    event.orderId(), e.getClass().getSimpleName());
        }
    }
}
