package web.mvc.maju_back.subscription.dto;

//빌링키 저장까지 끝낸 후, 실제 정기 결제 호출에 필요한 값
public record SubscriptionInfo(
        String customerKey,
        Long subscriptionProductId,
        Long amount
) {
}
