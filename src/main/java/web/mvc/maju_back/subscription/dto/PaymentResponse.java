package web.mvc.maju_back.subscription.dto;

import java.time.Instant;

import web.mvc.maju_back.subscription.domain.MemberPayment;

public record PaymentResponse(
        Long paymentId,
        String productName,
        Long amount,
        String status,
        Instant approvedAt,
        Instant canceledAt
) {
    public static PaymentResponse from(MemberPayment memberPayment) {
        var payment = memberPayment.getPayment();
        return new PaymentResponse(
                payment.getId(),
                payment.getSubscriptionProduct().getName(),
                payment.getAmount(),
                memberPayment.getStatus().name(),
                payment.getApprovedAt(),
                payment.getCanceledAt());
    }
}
