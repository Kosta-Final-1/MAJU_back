package web.mvc.maju_back.subscription.dto;

import jakarta.validation.constraints.NotNull;

public record SubscriptionPrepareRequest(
        @NotNull
        Long subscriptionProductId
) {
}
