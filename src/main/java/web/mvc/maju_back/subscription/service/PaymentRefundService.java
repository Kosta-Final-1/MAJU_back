package web.mvc.maju_back.subscription.service;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.dto.RefundTarget;
import web.mvc.maju_back.subscription.exception.RefundNotAllowedException;
import web.mvc.maju_back.subscription.toss.TossPaymentClient;
import web.mvc.maju_back.subscription.toss.exception.TossDeclinedException;
import web.mvc.maju_back.subscription.toss.exception.TossResultUnknownException;

//환불 순서를 조립. 토스 호출은 트랜잭션 밖에서 함
@Service
@RequiredArgsConstructor
public class PaymentRefundService {

    private final SubscriptionLifecycleService lifecycleService;
    private final TossPaymentClient tossPaymentClient;

    public void refund(Long memberId, Long paymentId, String reason) {
        RefundTarget target = lifecycleService.checkRefundable(memberId, paymentId);
        try {
            tossPaymentClient.cancel(target.paymentKey(), reason, "refund-" + paymentId);
        } catch (TossDeclinedException e) {
            throw new RefundNotAllowedException();
        } catch (TossResultUnknownException e) {
            //취소가 확인될 때만 저장. 아니면 502를 주고 같은 요청을 다시 보내게 함
            boolean canceled = tossPaymentClient.findByOrderId(target.orderId())
                    .filter(found -> "CANCELED".equals(found.status()))
                    .isPresent();
            if (!canceled) {
                throw e;
            }
        }
        lifecycleService.recordRefund(memberId, paymentId, reason);
    }
}
