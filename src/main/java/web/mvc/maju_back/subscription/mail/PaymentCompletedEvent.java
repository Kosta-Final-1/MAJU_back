package web.mvc.maju_back.subscription.mail;

import java.time.Instant;

//결제 완료 메일에 필요한 값. 커밋 뒤에는 지연 로딩을 할 수 없으므로 값을 미리 담는다
public record PaymentCompletedEvent(
        String email,
        String nickname,
        String productName,
        int personaLimit,
        long amount,
        String orderId,
        Instant approvedAt,
        Instant nextBillingAt) {
}
