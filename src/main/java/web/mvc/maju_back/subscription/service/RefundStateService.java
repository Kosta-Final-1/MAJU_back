package web.mvc.maju_back.subscription.service;

import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.domain.MemberPayment;
import web.mvc.maju_back.subscription.domain.constant.PaymentStatus;
import web.mvc.maju_back.subscription.dto.RefundTarget;
import web.mvc.maju_back.subscription.exception.PaymentNotFoundException;
import web.mvc.maju_back.subscription.exception.RefundNotAllowedException;
import web.mvc.maju_back.subscription.repository.MemberPaymentRepository;

//환불 조건 확인과 결과 저장. 토스 호출은 PaymentRefundService가 한다
@Service
@RequiredArgsConstructor
public class RefundStateService {

    private static final Duration REFUND_PERIOD = Duration.ofDays(7); //승인 시각부터 7일

    private final MemberPaymentRepository memberPaymentRepository;
    private final SubscriptionAccess access;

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
        access.lockMember(memberId);
        Subscription subscription = access.lockSubscription(memberId);
        MemberPayment target = findPayment(memberId, paymentId);

        if (target.getStatus() == PaymentStatus.CANCELED) { //같은 요청이 겹친 경우
            return;
        }
        target.cancel();
        target.getPayment().cancel(Instant.now(), reason);
        if (subscription.hasPaidBenefit()) {
            access.expire(subscription, memberId);
        }
    }

    private MemberPayment findPayment(Long memberId, Long paymentId) {
        return memberPaymentRepository.findByPaymentIdAndMemberId(paymentId, memberId)
                .orElseThrow(PaymentNotFoundException::new);
    }
}
