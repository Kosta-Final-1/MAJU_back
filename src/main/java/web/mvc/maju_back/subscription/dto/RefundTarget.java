package web.mvc.maju_back.subscription.dto;

//토스에 환불을 요청할 때 필요한 값
public record RefundTarget(
        String paymentKey,
        String orderId
) {
}
