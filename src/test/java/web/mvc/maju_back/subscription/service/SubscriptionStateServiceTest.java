package web.mvc.maju_back.subscription.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.subscription.domain.Payment;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.domain.SubscriptionProduct;
import web.mvc.maju_back.subscription.mail.PaymentCompletedEvent;
import web.mvc.maju_back.subscription.repository.MemberPaymentRepository;
import web.mvc.maju_back.subscription.repository.PaymentRepository;
import web.mvc.maju_back.subscription.repository.SubscriptionProductRepository;
import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

class SubscriptionStateServiceTest {

    private final SubscriptionRepository subscriptions = mock(SubscriptionRepository.class);
    private final SubscriptionProductRepository products = mock(SubscriptionProductRepository.class);
    private final MemberRepository members = mock(MemberRepository.class);
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final SubscriptionStateService service = new SubscriptionStateService(
            subscriptions, products, members, payments, mock(MemberPaymentRepository.class), publisher,
            mock(PersonaActivationService.class));

    @BeforeEach
    void setUp() {
        var member = new Member("member@example.com", "hash", "마주");
        var product = mock(SubscriptionProduct.class);
        when(product.getName()).thenReturn("월간구독");
        when(product.getPrice()).thenReturn(9900L);
        when(product.getPeriodMonths()).thenReturn(1);
        when(product.getPersonaLimit()).thenReturn(5);

        when(members.getReferenceById(1L)).thenReturn(member);
        when(products.getReferenceById(2L)).thenReturn(product);
        when(payments.save(any(Payment.class))).thenAnswer(call -> call.getArgument(0));
        when(subscriptions.findForUpdateByMemberId(1L))
                .thenReturn(Optional.of(Subscription.createPending(member, product)));
    }

    @Test
    void publishesEventWhenPaid() {
        var approvedAt = Instant.parse("2026-12-23T05:00:00Z");

        service.markFirstPaymentPaid(1L, 2L, "sub-1-100", "payment-key", approvedAt);

        verify(publisher).publishEvent(new PaymentCompletedEvent(
                "member@example.com", "마주", "월간구독", 5, 9900L, "sub-1-100",
                approvedAt, Instant.parse("2027-01-23T15:00:00Z")));
    }

    @Test
    void publishesNothingWhenFailed() {
        service.markFirstPaymentFailed(1L, 2L, "sub-1-100", "REJECT_CARD_PAYMENT");

        verifyNoInteractions(publisher);
    }
}
