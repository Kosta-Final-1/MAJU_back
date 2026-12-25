package web.mvc.maju_back.subscription.service;

import java.time.Instant;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.subscription.domain.MemberPayment;
import web.mvc.maju_back.subscription.domain.Payment;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.domain.SubscriptionProduct;
import web.mvc.maju_back.subscription.domain.constant.PaymentStatus;
import web.mvc.maju_back.subscription.domain.constant.SubscriptionStatus;
import web.mvc.maju_back.subscription.dto.SubscriptionChargeInfo;
import web.mvc.maju_back.subscription.dto.SubscriptionInfo;
import web.mvc.maju_back.subscription.exception.SubscriptionAlreadyExistsException;
import web.mvc.maju_back.subscription.exception.SubscriptionNotFoundException;
import web.mvc.maju_back.subscription.exception.SubscriptionProductNotFoundException;
import web.mvc.maju_back.subscription.mail.PaymentCompletedEvent;
import web.mvc.maju_back.subscription.repository.MemberPaymentRepository;
import web.mvc.maju_back.subscription.repository.PaymentRepository;
import web.mvc.maju_back.subscription.repository.SubscriptionProductRepository;
import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

//구독과 결제 상태를 저장한다. 외부 호출(토스) 없이 짧은 트랜잭션만 담당하는 서비스 클래스
@Service
@RequiredArgsConstructor
public class SubscriptionStateService {

    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionProductRepository subscriptionProductRepository;
    private final MemberRepository memberRepository;
    private final PaymentRepository paymentRepository;
    private final MemberPaymentRepository memberPaymentRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PersonaActivationService personaActivationService;

    //구독을 생성하는 메서드 -> 실제 결제되어서 구독이 활성화되기 전 상태를 만든다
    //디비에 구독 내용이 없으면 PENDING으로 만들고, FAILED/EXPIRED면 PENDING으로 되돌림. 이용 중이면 거부한다
    @Transactional
    public SubscriptionInfo prepareSubscription(Long memberId, Long productId) {

        //사용자가 고른 상품 id로 상품을 찾음 -> 없으면 '상품 없음'으로 예외
        var subScriptionProduct = subscriptionProductRepository.findById(productId)
                .orElseThrow(() -> new SubscriptionNotFoundException());

        //memberId를 기준으로 비관적 락을 건 다음 member의 구독 조회
        Optional<Subscription> existing = subscriptionRepository.findForUpdateByMemberId(memberId);
        Subscription subscription;

        if (existing.isPresent()) { //이미 구독을 가지고 있는 회원이면
            subscription = existing.get();
        } else { //처음 구독하는 회원이면
            var member = memberRepository.getReferenceById(memberId);
            var newSubscription = Subscription.createPending(member, subScriptionProduct); //pending 상태를 가지는 구독 생성
            subscription = subscriptionRepository.save(newSubscription);
        }

        //유료혜택이 아닌 구독상태이면(ACTIVE가 아닌 상태들인지 확인)
        if (subscription.getStatus() == SubscriptionStatus.PENDING
                || subscription.getStatus() == SubscriptionStatus.FAILED
                || subscription.getStatus() == SubscriptionStatus.EXPIRED) {
            subscription.backToPending(subScriptionProduct); //구독 상품(월간 or 연간)을 저장하고 pending 상태로 되돌림
        } else {
            throw new SubscriptionAlreadyExistsException(); //이미 활성화된 구독이 있을 경우 예외처리
        }
        return new SubscriptionInfo(subscription.getCustomerKey(),
                subScriptionProduct.getId(), subScriptionProduct.getPrice());
    }

    //빌링키 발급(외부 호출) 전에 구독을 선점함 -> PENDING인 구독만 PROCESSING으로 바꿔 동시 요청을 막는다
    @Transactional
    public void claimPendingSubscription(Long memberId, Long productId, String customerKey) {

        //memberId에 해당하는 구독 행을 잠구면서 가져오기 -> 동시 요청이 같은 행을 선점하지 못하게 함
        var subscription = subscriptionRepository.findForUpdateByMemberId(memberId)
                .orElseThrow(() -> new SubscriptionNotFoundException());

        //PENDING 상태인지 검증
        validatePending(subscription, productId, customerKey, SubscriptionStatus.PENDING);

        subscription.markProcessing(); //이 구독을 선점
    }

    //빌링키 발급(카드 등록) 자체가 실패했을때 선점을 풀어줌. 이 시점엔 Payment를 만들 정보(orderId 등)가 없음
    @Transactional
    public void markBillingKeyFailed(Long memberId) {
        subscriptionRepository.findForUpdateByMemberId(memberId)
                .orElseThrow(() -> new SubscriptionNotFoundException())
                .markFailed();
    }

    //빌링키 암호화 해서 저장
    @Transactional
    public SubscriptionChargeInfo saveBillingKey(Long memberId, Long productId, String customerKey, String billingKeyEncrypted) {

        //memberId에 해당하는 구독 행을 잠구면서 가져오기
        var subscription = subscriptionRepository.findForUpdateByMemberId(memberId)
                .orElseThrow(() -> new SubscriptionNotFoundException());

        //이 요청이 선점(claimPendingSubscription)한 PROCESSING 상태가 맞는지 검증
        validatePending(subscription, productId, customerKey, SubscriptionStatus.PROCESSING);

        //빌링키 저장
        subscription.applyBillingKey(billingKeyEncrypted);

        var subscriptionProduct = subscription.getSubscriptionProduct(); //구독에 저장된 상품 가져오기

        //orderId 만들기
        String orderId = "sub-" + subscription.getId() + "-" + Instant.now().toEpochMilli();

        return new SubscriptionChargeInfo(subscriptionProduct.getId(), subscriptionProduct.getName(),
                subscriptionProduct.getPrice(), orderId);
    }

    //토스가 결제를 승인했을때 호출되는 메서드
    //회원 id, 상품id, 주문번호, paymentKey, 승인시각을 받아 저장함
    @Transactional
    public void markFirstPaymentPaid(Long memberId, Long productId, String orderId,
                                      String paymentKey, Instant approvedAt) {

        //페르소나 생성·수정과 같은 순서(회원 → 구독)로 잠금
        memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE);

        //프록시 member 객체를 가져옴 -> 회원을 저장할때 '연결'만 필요하기 때문에
        var member = memberRepository.getReferenceById(memberId);

        //프록시 subscriptionProduct 객체를 가져옴
        var subscriptionProduct = subscriptionProductRepository.getReferenceById(productId);

        //결제 정보 저장
        var payment = paymentRepository.save(Payment.createPaid(subscriptionProduct, orderId,
                paymentKey, approvedAt));

        //멤버결제 정보 저장(PAID 상태)
        memberPaymentRepository.save(MemberPayment.create(member, payment, PaymentStatus.PAID));

        //구독을 못찾으면 예외를 던지고 찾으면 active로 상태 바꾸면서 다음 결제일 계산하기
        var subscription = subscriptionRepository.findForUpdateByMemberId(memberId)
                .orElseThrow(() -> new SubscriptionNotFoundException());
        subscription.activateFirstPayment(approvedAt);
        personaActivationService.restore(memberId, subscriptionProduct.getPersonaLimit());

        //커밋이 끝난 뒤 결제 완료 메일이 나감
        eventPublisher.publishEvent(new PaymentCompletedEvent(
                member.getEmail(), member.getNickname(),
                subscriptionProduct.getName(), subscriptionProduct.getPersonaLimit(),
                payment.getAmount(), orderId, approvedAt, subscription.getNextBillingAt()));
    }

    //토스가 결제를 거절했을때 호출됨
    @Transactional
    public void markFirstPaymentFailed(Long memberId, Long productId, String orderId, String failureCode) {
        var member = memberRepository.getReferenceById(memberId);
        var subscriptionProduct = subscriptionProductRepository.getReferenceById(productId);
        var payment = paymentRepository.save(Payment.createFailed(subscriptionProduct, orderId, failureCode));

        //실패 기록하기
        memberPaymentRepository.save(MemberPayment.create(member, payment, PaymentStatus.FAILED));

        subscriptionRepository.findForUpdateByMemberId(memberId)
                .orElseThrow(() -> new SubscriptionNotFoundException())
                .markFailed();
    }

    //===================헬퍼 메서드====================//
    private void validatePending(Subscription subscription, Long productId, String customerKey, SubscriptionStatus expectedStatus) {
       //(1) 구독 상태가 기대한 상태(PENDING 또는 PROCESSING)가 맞는지 검증
        if (subscription.getStatus() != expectedStatus
                || !subscription.getCustomerKey().equals(customerKey) //(2)요청으로 들어온 customerKey가 디비에 저장된 값이 맞는지 검증
                || !subscription.getSubscriptionProduct().getId().equals(productId)) { //구독을 생성했을때 저장한 product가 맞는지 검증
            throw new SubscriptionNotFoundException(); //구독을 못찾았다는 예외
        }
    }
}
