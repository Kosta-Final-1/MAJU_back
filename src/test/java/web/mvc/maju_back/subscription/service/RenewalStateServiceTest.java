package web.mvc.maju_back.subscription.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.subscription.domain.Payment;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.domain.SubscriptionProduct;
import web.mvc.maju_back.subscription.domain.constant.SubscriptionStatus;
import web.mvc.maju_back.subscription.dto.RenewalTarget;
import web.mvc.maju_back.subscription.repository.MemberPaymentRepository;
import web.mvc.maju_back.subscription.repository.PaymentRepository;
import web.mvc.maju_back.subscription.repository.SubscriptionProductRepository;

class RenewalStateServiceTest {

    private final SubscriptionAccess access = mock(SubscriptionAccess.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final SubscriptionProductRepository products = mock(SubscriptionProductRepository.class);
    private final RenewalStateService service = new RenewalStateService(
            mock(MemberRepository.class), mock(MemberPaymentRepository.class), payments, products, access);

    //재구독 준비가 날짜를 비운 뒤에 이전 승인이 돌아와도 청구 기록은 남긴다
    @Test
    void savesPaymentWhenResubscriptionHasStarted() {
        var product = mock(SubscriptionProduct.class);
        when(product.getPeriodMonths()).thenReturn(1);
        when(product.getPrice()).thenReturn(9900L);
        when(products.getReferenceById(2L)).thenReturn(product);
        var subscription = Subscription.createPending(mock(Member.class), product);
        subscription.activateFirstPayment(Instant.parse("2027-01-31T03:00:00Z"));
        subscription.expire();
        subscription.backToPending(product);
        when(access.lockSubscription(1L)).thenReturn(subscription);
        var target = new RenewalTarget(
                1L, "customer-key", "billing-key", 2L, "월간구독", 9900L, "sub-1-2027-02-28-2");

        service.recordRenewalPaid(target, "payment-key", Instant.parse("2027-03-01T00:00:00Z"));

        verify(payments).save(any(Payment.class));
        assertEquals(SubscriptionStatus.PENDING, subscription.getStatus());
    }
}
