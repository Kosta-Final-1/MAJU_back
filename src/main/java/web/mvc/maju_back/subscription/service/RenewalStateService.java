package web.mvc.maju_back.subscription.service;

import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.subscription.domain.MemberPayment;
import web.mvc.maju_back.subscription.domain.Payment;
import web.mvc.maju_back.subscription.domain.SubscriptionProduct;
import web.mvc.maju_back.subscription.domain.constant.PaymentStatus;
import web.mvc.maju_back.subscription.dto.RenewalTarget;
import web.mvc.maju_back.subscription.repository.MemberPaymentRepository;
import web.mvc.maju_back.subscription.repository.PaymentRepository;
import web.mvc.maju_back.subscription.repository.SubscriptionProductRepository;

//갱신 결제 대상 확인과 결과 저장. 토스 호출은 SubscriptionRenewalService가 한다
@Service
@RequiredArgsConstructor
public class RenewalStateService {

    private final MemberRepository memberRepository;
    private final MemberPaymentRepository memberPaymentRepository;
    private final PaymentRepository paymentRepository;
    private final SubscriptionProductRepository subscriptionProductRepository;
    private final SubscriptionAccess access;

    //갱신 결제 대상이면 필요한 값을 돌려줌. 탈퇴한 회원은 결제하지 않고 만료
    @Transactional
    public Optional<RenewalTarget> prepareRenewal(Long memberId, Instant now) {
        boolean activeMember = access.lockMember(memberId);
        Subscription subscription = access.lockSubscription(memberId);
        if (!subscription.isBillable(now)) {
            return Optional.empty();
        }
        if (!activeMember) {
            subscription.expire();
            return Optional.empty();
        }
        SubscriptionProduct product = subscription.getSubscriptionProduct();
        return Optional.of(new RenewalTarget(memberId, subscription.getCustomerKey(),
                subscription.getBillingKeyEncrypted(), product.getId(), product.getName(),
                product.getPrice(), subscription.renewalOrderId()));
    }

    @Transactional
    public void recordRenewalPaid(RenewalTarget target, String paymentKey, Instant approvedAt) {
        access.lockMember(target.memberId());
        Subscription subscription = access.lockSubscription(target.memberId());
        if (paymentRepository.existsByOrderId(target.orderId())) {
            return;
        }
        SubscriptionProduct product = subscriptionProductRepository.getReferenceById(target.productId());
        savePayment(target.memberId(),
                Payment.createPaid(product, target.orderId(), paymentKey, approvedAt), PaymentStatus.PAID);
        if (subscription.getStartedAt() == null) { //재구독을 새로 시작한 상태. 청구 기록만 남김
            return;
        }
        subscription.renew();
    }

    @Transactional
    public void recordRenewalFailed(RenewalTarget target, String failureCode, Instant now) {
        access.lockMember(target.memberId());
        Subscription subscription = access.lockSubscription(target.memberId());
        if (paymentRepository.existsByOrderId(target.orderId())) {
            return;
        }
        SubscriptionProduct product = subscriptionProductRepository.getReferenceById(target.productId());
        savePayment(target.memberId(),
                Payment.createFailed(product, target.orderId(), failureCode), PaymentStatus.FAILED);
        if (subscription.isBillable(now) && subscription.recordRenewalFailure(now)) {
            access.expire(subscription, target.memberId());
        }
    }

    private void savePayment(Long memberId, Payment payment, PaymentStatus status) {
        paymentRepository.save(payment);
        memberPaymentRepository.save(
                MemberPayment.create(memberRepository.getReferenceById(memberId), payment, status));
    }
}
