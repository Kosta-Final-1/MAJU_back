package web.mvc.maju_back.subscription.service;

import web.mvc.maju_back.subscription.repository.SubscriptionProductRepository;
import web.mvc.maju_back.subscription.repository.PaymentRepository;
import web.mvc.maju_back.subscription.dto.RenewalTarget;
import web.mvc.maju_back.subscription.domain.SubscriptionProduct;
import web.mvc.maju_back.subscription.domain.Payment;
import java.util.Optional;
import web.mvc.maju_back.subscription.repository.MemberPaymentRepository;
import web.mvc.maju_back.subscription.exception.RefundNotAllowedException;
import web.mvc.maju_back.subscription.exception.PaymentNotFoundException;
import web.mvc.maju_back.subscription.dto.RefundTarget;
import web.mvc.maju_back.subscription.domain.constant.PaymentStatus;
import web.mvc.maju_back.subscription.domain.MemberPayment;
import java.time.Instant;
import java.time.Duration;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.exception.SubscriptionNotCancelableException;
import web.mvc.maju_back.subscription.exception.SubscriptionNotFoundException;
import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

//해지·환불·갱신·만료의 상태 저장. 토스 호출은 여기서 하지 않는다
@Service
@RequiredArgsConstructor
public class SubscriptionLifecycleService {

    private static final Duration REFUND_PERIOD = Duration.ofDays(7); //승인 시각부터 7일

    private final SubscriptionRepository subscriptionRepository;
    private final MemberRepository memberRepository;
    private final PersonaActivationService personaActivationService;
    private final MemberPaymentRepository memberPaymentRepository;
    private final PaymentRepository paymentRepository;
    private final SubscriptionProductRepository subscriptionProductRepository;

    @Transactional
    public void cancel(Long memberId) {
        lockMember(memberId);
        Subscription subscription = lockSubscription(memberId);

        switch (subscription.getStatus()) {
            case ACTIVE -> subscription.scheduleCancel();
            case PAST_DUE -> expire(subscription, memberId); //이용 기간이 이미 끝남
            default -> throw new SubscriptionNotCancelableException();
        }
    }

    //본인의 가장 최근 결제이고 7일 이내일 때만 환불 가능
    @Transactional(readOnly = true)
    public RefundTarget checkRefundable(Long memberId, Long paymentId) {
        MemberPayment target = findPayment(memberId, paymentId);
        boolean latest = memberPaymentRepository
                .findFirstByMemberIdAndStatusNotOrderByIdDesc(memberId, PaymentStatus.FAILED)
                .filter(found -> found.getId().equals(target.getId()))
                .isPresent();

        if (!latest || target.getStatus() != PaymentStatus.PAID
                || Instant.now().isAfter(target.getPayment().getApprovedAt().plus(REFUND_PERIOD))) {
            throw new RefundNotAllowedException();
        }
        return new RefundTarget(target.getPayment().getPaymentKey(), target.getPayment().getOrderId());
    }

    //환불을 기록하고 구독을 바로 만료
    @Transactional
    public void recordRefund(Long memberId, Long paymentId, String reason) {
        lockMember(memberId);
        Subscription subscription = lockSubscription(memberId);
        MemberPayment target = findPayment(memberId, paymentId);

        if (target.getStatus() == PaymentStatus.CANCELED) { //같은 요청이 겹친 경우
            return;
        }
        target.cancel();
        target.getPayment().cancel(Instant.now(), reason);
        if (subscription.hasPaidBenefit()) {
            expire(subscription, memberId);
        }
    }

    //갱신 결제 대상이면 필요한 값을 돌려줌. 탈퇴한 회원은 결제하지 않고 만료
    @Transactional
    public Optional<RenewalTarget> prepareRenewal(Long memberId, Instant now) {
        boolean activeMember = lockMember(memberId);
        Subscription subscription = lockSubscription(memberId);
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
        lockMember(target.memberId());
        Subscription subscription = lockSubscription(target.memberId());
        if (paymentRepository.existsByOrderId(target.orderId())) {
            return;
        }
        SubscriptionProduct product = subscriptionProductRepository.getReferenceById(target.productId());
        savePayment(target.memberId(),
                Payment.createPaid(product, target.orderId(), paymentKey, approvedAt), PaymentStatus.PAID);
        subscription.renew();
    }

    @Transactional
    public void recordRenewalFailed(RenewalTarget target, String failureCode, Instant now) {
        lockMember(target.memberId());
        Subscription subscription = lockSubscription(target.memberId());
        if (paymentRepository.existsByOrderId(target.orderId())) {
            return;
        }
        SubscriptionProduct product = subscriptionProductRepository.getReferenceById(target.productId());
        savePayment(target.memberId(),
                Payment.createFailed(product, target.orderId(), failureCode), PaymentStatus.FAILED);
        if (subscription.isBillable(now) && subscription.recordRenewalFailure(now)) {
            expire(subscription, target.memberId());
        }
    }

    //해지 예약한 구독을 이용 기간이 끝난 뒤 만료
    @Transactional
    public void expireCanceled(Long memberId, Instant now) {
        lockMember(memberId);
        Subscription subscription = lockSubscription(memberId);
        if (subscription.isCancelDue(now)) {
            expire(subscription, memberId);
        }
    }

    private void savePayment(Long memberId, Payment payment, PaymentStatus status) {
        paymentRepository.save(payment);
        memberPaymentRepository.save(
                MemberPayment.create(memberRepository.getReferenceById(memberId), payment, status));
    }

    private MemberPayment findPayment(Long memberId, Long paymentId) {
        return memberPaymentRepository.findByPaymentIdAndMemberId(paymentId, memberId)
                .orElseThrow(PaymentNotFoundException::new);
    }

    //페르소나 생성·수정과 같은 순서(회원 → 구독)로 잠금. 탈퇴한 회원이면 false
    private boolean lockMember(Long memberId) {
        return memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .isPresent();
    }

    private Subscription lockSubscription(Long memberId) {
        return subscriptionRepository.findForUpdateByMemberId(memberId)
                .orElseThrow(SubscriptionNotFoundException::new);
    }

    private void expire(Subscription subscription, Long memberId) {
        subscription.expire();
        personaActivationService.deactivateOverLimit(memberId, Subscription.FREE_PERSONA_LIMIT);
    }
}
