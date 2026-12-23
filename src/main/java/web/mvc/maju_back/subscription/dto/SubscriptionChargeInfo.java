package web.mvc.maju_back.subscription.dto;

public record SubscriptionChargeInfo(

        Long subscriptionProductId,
        String subscriptionProductName,
        Long amount,
        String orderId
) {
}
