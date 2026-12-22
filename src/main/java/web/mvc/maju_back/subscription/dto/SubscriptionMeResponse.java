package web.mvc.maju_back.subscription.dto;

import java.time.Instant;

import web.mvc.maju_back.subscription.domain.Subscription;

public record SubscriptionMeResponse(
        String status,
        Long productId,
        String productName,
        Long price,
        Instant startedAt,
        Instant currentPeriodEnd,
        Instant nextBillingAt,
        int personaLimit
) {
    private static final int FREE_PERSONA_LIMIT = 3;

    //유료 혜택이 있는 구독 정보를 응답으로 변환
    public static SubscriptionMeResponse from(Subscription subscription) {
        var product = subscription.getSubscriptionProduct();
        return new SubscriptionMeResponse(
                subscription.getStatus().name(),
                product.getId(),
                product.getName(),
                product.getPrice(),
                subscription.getStartedAt(),
                subscription.getCurrentPeriodEnd(),
                subscription.getNextBillingAt(),
                product.getPersonaLimit());
    }

    //무료 회원, 혹은 유료 혜택이 없는 상태(PENDING/FAILED/EXPIRED)
    public static SubscriptionMeResponse free() {
        return new SubscriptionMeResponse("FREE", null, null, null, null, null, null, FREE_PERSONA_LIMIT);
    }
}
