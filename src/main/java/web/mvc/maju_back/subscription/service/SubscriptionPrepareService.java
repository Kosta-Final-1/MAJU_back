package web.mvc.maju_back.subscription.service;

import java.util.Optional;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.dto.SubscriptionPrepareRequest;
import web.mvc.maju_back.subscription.dto.SubscriptionCreateResponse;
import web.mvc.maju_back.subscription.dto.SubscriptionChargeInfo;
import web.mvc.maju_back.subscription.dto.SubscriptionCreateRequest;
import web.mvc.maju_back.subscription.dto.SubscriptionInfo;
import web.mvc.maju_back.subscription.exception.PaymentDeclinedException;
import web.mvc.maju_back.subscription.toss.TossBillingKeyResponse;
import web.mvc.maju_back.subscription.toss.TossPaymentClient;
import web.mvc.maju_back.subscription.toss.TossPaymentResponse;
import web.mvc.maju_back.subscription.toss.exception.TossDeclinedException;
import web.mvc.maju_back.subscription.toss.exception.TossResultUnknownException;

//외부 호출(토스)과 상태 저장을 순서대로 조립하는 서비스
//트랜잭션은 SubscriptionStateService 쪽에만 있음!!!!!
@Service
@RequiredArgsConstructor
public class SubscriptionPrepareService {

    private static final String ORDER_NAME_SUFFIX = " 구독"; //토스 결제창에 보여줄 단어를 상수로 정의
    private static final String RESULT_UNKNOWN_NOT_FOUND = "RESULT_UNKNOWN_NOT_FOUND"; //재조회했는데도 결제를 못찾았다는 실패사유 코드로 쓸 문자열
    private static final String RECONCILE_UNAVAILABLE = "RECONCILE_UNAVAILABLE"; //재조회마저 실패해서 결제 여부를 확인 못했다는 실패사유 코드. orderId로 수동 확인 필요

    private final TossPaymentClient tossPaymentClient;
    private final BillingKeyEncryptor billingKeyEncryptor;
    private final SubscriptionStateService subscriptionStateService;

    //카드 등록 준비: customerKey와 결제 금액을 내려줌
    public SubscriptionCreateResponse prepare(Long memberId, SubscriptionPrepareRequest request) {

        //구독 정보 찾기
        var subscriptionInfo = subscriptionStateService.prepareSubscription(memberId, request.subscriptionProductId());

        //고객키랑 금액 응답
        return new SubscriptionCreateResponse(subscriptionInfo.customerKey(), subscriptionInfo.amount());
    }

    //구독 시작 메서드 (빌링키 발급 → 자동결제 승인 → 결과 저장)
    public SubscriptionCreateOutcome createSubscription(Long memberId, SubscriptionCreateRequest request) {

        //PENDING인 구독을 선점(PROCESSING으로 전환) -> 동시 요청이 같은 구독으로 들어오지 못하게 막음
        subscriptionStateService.claimPendingSubscription(memberId, request.productId(), request.customerKey());

        //토스에게 authKey를 기반으로 빌링키를 발급해달라고 요청 -> 실제로 토스와 통신함
        TossBillingKeyResponse billingKeyResponse;
        try {
            billingKeyResponse = tossPaymentClient.issueBillingKey(request.authKey(), request.customerKey());
        } catch (TossDeclinedException e) {
            //카드 등록 자체가 거절됨 -> 선점(PROCESSING)을 풀어줘야 재시도할 수 있음
            subscriptionStateService.markBillingKeyFailed(memberId);
            throw new PaymentDeclinedException();
        } catch (TossResultUnknownException e) {
            //카드 등록 결과를 모름(타임아웃 등) -> 빌링키는 orderId 같은 조회 수단이 없어 재조회가 불가능함. 선점만 풀고 재시도하게 함
            subscriptionStateService.markBillingKeyFailed(memberId);
            throw e;
        }

        //받은 빌링키를 암호화
        String billingKeyEncrypted = billingKeyEncryptor.encrypt(billingKeyResponse.billingKey());

        //암호화된 빌링키를 저장하고, 다음 결제 호출에 쓸 정보(구독상품id,구독상품이름,금액,주문번호)를 받음
        //빌링키가 저장될때 orderId가 만들어짐
        var subscriptionChargeInfo = subscriptionStateService.saveBillingKey(
                memberId, request.productId(), request.customerKey(), billingKeyEncrypted);

        return charge(memberId, subscriptionChargeInfo, billingKeyResponse.billingKey(), request.customerKey());
    }

    //========================헬퍼 메서드=============================//

    //실제 결제 승인 호출
    private SubscriptionCreateOutcome charge(
            Long memberId, SubscriptionChargeInfo chargeInfo, String billingKey, String customerKey) {
        try {
            //토스에게 빌링키로 자동결제 승인해달라고 호출
            var tossPaymentResponse = tossPaymentClient.charge(
                    billingKey, customerKey, chargeInfo.amount(), chargeInfo.orderId(),
                    chargeInfo.subscriptionProductName() + ORDER_NAME_SUFFIX);

            //성공하면 결제와 구독 상태 확정
            subscriptionStateService.markFirstPaymentPaid(
                    memberId, chargeInfo.subscriptionProductId(), chargeInfo.orderId(),
                    tossPaymentResponse .paymentKey(), tossPaymentResponse .approvedAt().toInstant());

            return SubscriptionCreateOutcome.CREATED;

        } catch (TossDeclinedException e) {
            //토스가 거절하면, 실패 기록 남김
            subscriptionStateService.markFirstPaymentFailed(
                    memberId, chargeInfo.subscriptionProductId(), chargeInfo.orderId(), e.getCode());
            throw new PaymentDeclinedException();
        } catch (TossResultUnknownException e) {
            //결과를 모르면(ex. 타임아웃) 바로 실패처리 하지 않고 '재조회'
            return reconcile(memberId, chargeInfo);
        }
    }

    //결과를 모름: 그 자리에서 재조회해 확정함
    private SubscriptionCreateOutcome reconcile(Long memberId, SubscriptionChargeInfo chargeInfo) {

        Optional<TossPaymentResponse> found;

        try {
            found = tossPaymentClient.findByOrderId(chargeInfo.orderId());
        } catch (TossResultUnknownException e) {
            //재조회마저 실패: 결제 여부를 확정할 수 없으므로 기록을 남기고 실패 처리. orderId로 수동 확인 필요
            subscriptionStateService.markFirstPaymentFailed(
                    memberId, chargeInfo.subscriptionProductId(), chargeInfo.orderId(), RECONCILE_UNAVAILABLE);
            return SubscriptionCreateOutcome.PENDING_CONFIRMATION;
        }

        //주문번호로 '이 주문이 어떻게 됐는지' 재조회
        if (found.isPresent() && "DONE".equals(found.get().status())) {
            var tossPaymentResponse = found.get();
            subscriptionStateService.markFirstPaymentPaid(
                    memberId, chargeInfo.subscriptionProductId(), chargeInfo.orderId(),
                    tossPaymentResponse.paymentKey(), tossPaymentResponse.approvedAt().toInstant());

            return SubscriptionCreateOutcome.CREATED;
        }

        //재조회는 했지만, DONE이 아니면 fail로 기록
        subscriptionStateService.markFirstPaymentFailed(
                memberId, chargeInfo.subscriptionProductId(), chargeInfo.orderId(), RESULT_UNKNOWN_NOT_FOUND);
        throw new PaymentDeclinedException();
    }
}
