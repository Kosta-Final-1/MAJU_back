package web.mvc.maju_back.subscription.toss;

import java.time.OffsetDateTime;

//결제 승인과 조회관련 응답을 방음
// status는 DONE, CANCELED, ABORTED 같은 토스의 값이다.
public record TossPaymentResponse(
        String paymentKey,
        String orderId,
        String status,
        Long totalAmount,
        OffsetDateTime approvedAt
) {
}
