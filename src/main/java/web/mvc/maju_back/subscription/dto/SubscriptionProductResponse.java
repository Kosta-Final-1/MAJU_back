package web.mvc.maju_back.subscription.dto;

import web.mvc.maju_back.subscription.domain.SubscriptionProduct;

public record SubscriptionProductResponse(
        Long productId, String productName, Long price, int periodMonths, int personaLimit) {

    public static SubscriptionProductResponse from(SubscriptionProduct product) {
        return new SubscriptionProductResponse(
                product.getId(),
                product.getName(),
                product.getPrice(),
                product.getPeriodMonths(),
                product.getPersonaLimit()
        );
    }
}
