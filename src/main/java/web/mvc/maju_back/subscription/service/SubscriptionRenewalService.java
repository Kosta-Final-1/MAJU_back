package web.mvc.maju_back.subscription.service;

import java.time.Instant;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.dto.RenewalTarget;
import web.mvc.maju_back.subscription.toss.TossPaymentClient;
import web.mvc.maju_back.subscription.toss.TossPaymentResponse;
import web.mvc.maju_back.subscription.toss.exception.TossDeclinedException;
import web.mvc.maju_back.subscription.toss.exception.TossResultUnknownException;

//갱신 결제 순서를 조립. 토스 호출은 트랜잭션 밖에서 함
@Service
@RequiredArgsConstructor
public class SubscriptionRenewalService {

    private static final String ORDER_NAME_SUFFIX = " 구독";

    private final RenewalStateService renewalStateService;
    private final TossPaymentClient tossPaymentClient;
    private final BillingKeyEncryptor billingKeyEncryptor;

    public void renew(Long memberId, Instant now) {
        renewalStateService.prepareRenewal(memberId, now).ifPresent(target -> charge(target, now));
    }

    private void charge(RenewalTarget target, Instant now) {
        try {
            var response = tossPaymentClient.charge(
                    billingKeyEncryptor.decrypt(target.billingKeyEncrypted()), target.customerKey(),
                    target.amount(), target.orderId(), target.productName() + ORDER_NAME_SUFFIX);
            recordPaid(target, response);
        } catch (TossDeclinedException e) {
            renewalStateService.recordRenewalFailed(target, e.getCode(), now);
        } catch (TossResultUnknownException e) {
            //없거나 진행 중이면 저장하지 않고 다음 실행에서 같은 주문번호로 다시 시도
            tossPaymentClient.findByOrderId(target.orderId()).ifPresent(found -> {
                if ("DONE".equals(found.status())) {
                    recordPaid(target, found);
                } else if ("ABORTED".equals(found.status())) {
                    renewalStateService.recordRenewalFailed(target, found.status(), now);
                }
            });
        }
    }

    private void recordPaid(RenewalTarget target, TossPaymentResponse response) {
        renewalStateService.recordRenewalPaid(target, response.paymentKey(), response.approvedAt().toInstant());
    }
}
