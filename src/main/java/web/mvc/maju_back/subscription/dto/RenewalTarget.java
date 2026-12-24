package web.mvc.maju_back.subscription.dto;

//갱신 결제에 필요한 값. 토스는 트랜잭션 밖에서 부르므로 미리 담아 둔다
public record RenewalTarget(
        Long memberId,
        String customerKey,
        String billingKeyEncrypted,
        Long productId,
        String productName,
        long amount,
        String orderId
) {
}
