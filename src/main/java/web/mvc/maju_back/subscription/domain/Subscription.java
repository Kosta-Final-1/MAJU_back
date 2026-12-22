package web.mvc.maju_back.subscription.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.subscription.domain.constant.SubscriptionStatus;

import java.time.Instant;
import java.util.UUID;

//회원마다 구독은 1개
@Entity
@Table(name = "subscriptions")
@Getter
@NoArgsConstructor
public class Subscription {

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
}

