package web.mvc.maju_back.subscription.domain;

import java.time.YearMonth;
import java.time.LocalDate;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.subscription.domain.constant.SubscriptionStatus;

import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

//회원마다 구독은 1개
@Entity
@Table(name = "subscriptions")
@Getter
@NoArgsConstructor
public class Subscription {

    public static final int FREE_PERSONA_LIMIT = 3; //무료 회원의 페르소나 한도

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY) //회원마다 구독은 하나
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY) //지금 구독 중인 상품
    @JoinColumn(name = "subscription_product_id", nullable = false)
    private SubscriptionProduct subscriptionProduct;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private SubscriptionStatus status;

    @Column(name = "customer_key", nullable = false, unique = true) //토스에서 회원을 구분하는 값
    private String customerKey;

    @Column(name = "billing_key_encrypted", length = 512) //암호화한 빌링키
    private String billingKeyEncrypted;

    @Column(name = "started_at") //첫 결제일. 다음 결제일 계산의 기준
    private Instant startedAt;

    @Column(name = "current_period_end") //이 날까지 이용할 수 있다
    private Instant currentPeriodEnd;

    @Column(name = "next_billing_at") //다음 결제 시도일. 해지하면 비움
    private Instant nextBillingAt;

    @Column(name = "renewal_failure_count", nullable = false)
    private int renewalFailureCount; //결제 시도를 최대 3번(결제 실패 횟수 기록)

    //생성자
    private Subscription(Member member, SubscriptionProduct subscriptionProduct) {
        this.member = member;
        this.subscriptionProduct = subscriptionProduct;
        this.customerKey = UUID.randomUUID().toString(); //토스페이먼츠에게 보낼 고객키를 uuid로 유일한 값으로 생성
        this.status = SubscriptionStatus.PENDING;
    }

    public static Subscription createPending(Member member, SubscriptionProduct subscriptionProduct) {
        return new Subscription(member, subscriptionProduct);
    }

    //유료 혜택이 있는 상태인지 상태값 확인(active, past_due(연체중 혜택유지),cancel_scheduled(해지신청+이용기간남음))
    //유료 혜택자이면 true, 아니면 false
    public boolean hasPaidBenefit() {
        return status == SubscriptionStatus.ACTIVE
                || status == SubscriptionStatus.PAST_DUE
                || status == SubscriptionStatus.CANCEL_SCHEDULED;
    }

    //구독에 실패했거나 만료된 회원이 다시 구독하려고 했을때 -> 새로운 행을 만들지 않고 같은 행을 재사용하기 위한 용도
    //FAILED와 EXPIRED 상태를 -> PENDING으로 바꾼다
    //빌링키를 다시 발급 받아야 함
    public void backToPending(SubscriptionProduct subscriptionProduct) {
        this.subscriptionProduct = subscriptionProduct;
        this.status = SubscriptionStatus.PENDING;
        this.billingKeyEncrypted = null;
        this.startedAt = null;
        this.currentPeriodEnd = null;
        this.nextBillingAt = null;
        this.renewalFailureCount = 0;
    }

    //카드 등록·첫 결제를 시작하기 직전에 이 구독을 선점함 -> 동시에 들어온 다른 요청이 끼어들지 못하게 막음
    public void markProcessing() {
        this.status = SubscriptionStatus.PROCESSING;
    }

    //빌링키를 저장 -> 이 시점엔 Payment가 아직 없음
    public void applyBillingKey(String billingKeyEncrypted) {
        this.billingKeyEncrypted = billingKeyEncrypted;
    }

    //첫 결제 승인 성공 -> 시작일을 기준으로 다음 결제일을 계산한다
    public void activateFirstPayment(Instant approvedAt) {
        this.status = SubscriptionStatus.ACTIVE;
        this.startedAt = approvedAt;

        this.currentPeriodEnd = computePeriodEnd(1); //이용 종료일
        this.nextBillingAt = computeNextBillingAt(1); //다음 결제일 = 이용 종료일 다음날
        this.renewalFailureCount = 0;
    }

    //결제 실패 기록
    public void markFailed() {
        this.status = SubscriptionStatus.FAILED;
    }

    //해지 예약. 이용 기간까지는 혜택을 유지하고 다음 결제만 멈춤
    public void scheduleCancel() {
        this.status = SubscriptionStatus.CANCEL_SCHEDULED;
        this.nextBillingAt = null;
    }

    //만료. 다시 구독하려면 카드를 새로 등록해야 하므로 빌링키를 지움
    public void expire() {
        this.status = SubscriptionStatus.EXPIRED;
        this.billingKeyEncrypted = null;
        this.nextBillingAt = null;
    }

    //갱신 결제 성공. 첫 결제일 기준으로 다음 회차를 계산함 (1/31 → 2/28 → 3/31)
    public void renew() {
        long months = ChronoUnit.MONTHS.between(
                YearMonth.from(startedAt.atZone(KST)), YearMonth.from(currentPeriodEnd.atZone(KST)));
        int cycle = (int) (months / subscriptionProduct.getPeriodMonths()) + 1;

        this.currentPeriodEnd = computePeriodEnd(cycle);
        this.renewalFailureCount = 0;
        //결제하는 사이에 해지했다면 낸 기간만 쓰고 끝나게 함
        if (status == SubscriptionStatus.ACTIVE || status == SubscriptionStatus.PAST_DUE) {
            this.status = SubscriptionStatus.ACTIVE;
            this.nextBillingAt = computeNextBillingAt(cycle);
        } else {
            this.status = SubscriptionStatus.CANCEL_SCHEDULED;
            this.nextBillingAt = null;
        }
    }

    //갱신 결제 거절. 하루 뒤에 다시 시도하고, 세 번째 실패면 true
    public boolean recordRenewalFailure(Instant now) {
        this.status = SubscriptionStatus.PAST_DUE;
        this.renewalFailureCount++;
        this.nextBillingAt = now.atZone(KST).toLocalDate().plusDays(1).atStartOfDay(KST).toInstant();
        return renewalFailureCount >= 3;
    }

    //갱신 결제를 해야 하는지
    public boolean isBillable(Instant now) {
        return (status == SubscriptionStatus.ACTIVE || status == SubscriptionStatus.PAST_DUE)
                && nextBillingAt != null && !nextBillingAt.isAfter(now);
    }

    //해지 예약한 구독의 마지막 이용일이 지났는지
    public boolean isCancelDue(Instant now) {
        return status == SubscriptionStatus.CANCEL_SCHEDULED
                && !currentPeriodEnd.plus(1, ChronoUnit.DAYS).isAfter(now);
    }

    //같은 회차의 같은 시도는 항상 같은 주문번호
    public String renewalOrderId() {
        return "sub-" + id + "-" + LocalDate.ofInstant(currentPeriodEnd, KST) + "-" + (renewalFailureCount + 1);
    }

    //===============================헬퍼 메서드=============================//

    //최초 결제일(startedAt)에서 결제 주기가 지난 날짜를 계산함 -> ex) 월간 구독이면 시작일 + 1개월
    //이용 종료일(이 날까지는 이용할 수 있다)
    private Instant computePeriodEnd(int billingCycle) {
        return startedAt.atZone(KST).toLocalDate()
                .plusMonths((long) subscriptionProduct.getPeriodMonths() * billingCycle)
                .atStartOfDay(KST)
                .toInstant();
    }

    //다음 결제일은 이용 종료일 다음날, 이용 종료일까지는 확실히 쓸 수 있어야 하므로 그날엔 결제하지 않음
    private Instant computeNextBillingAt(int billingCycle) {
        return computePeriodEnd(billingCycle).plus(1, ChronoUnit.DAYS);
    }
}

