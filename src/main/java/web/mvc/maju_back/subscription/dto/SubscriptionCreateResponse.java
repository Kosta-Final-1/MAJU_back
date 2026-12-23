package web.mvc.maju_back.subscription.dto;

public record SubscriptionCreateResponse(
        String customerKey,
        Long amount
) {
}
