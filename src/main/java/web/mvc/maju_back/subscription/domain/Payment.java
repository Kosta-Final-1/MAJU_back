package web.mvc.maju_back.subscription.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

//결제 한 건. 결제 결과를 안 뒤에만 만든다. 누구의 결제인지와 결제 상태는 MemberPayment에 있음
@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY) //결제 당시의 상품. 구독의 상품이 바뀌어도 그대로 남음
    @JoinColumn(name = "subscription_product_id", nullable = false)
    private SubscriptionProduct subscriptionProduct;

    @Column(name = "order_id", nullable = false, unique = true) //중복 결제를 막는 주문번호
    private String orderId;

    @Column(name = "payment_key") //토스가 결제마다 주는 번호
    private String paymentKey;

    @Column(name = "amount", nullable = false)
    private Long amount; //주문금액

    @Column(name = "approved_at")
    private Instant approvedAt; //결제 승인 시각

    @Column(name = "canceled_at")
    private Instant canceledAt; //결제 취소/환불 시각

    @Column(name = "cancel_reason")
    private String cancelReason; //환불 이유(토스페이먼츠는 환불이유가 필수적으로 들어감)

    @Column(name = "failure_code")
    private String failureCode;

    //생성자
    private Payment(SubscriptionProduct subscriptionProduct, String orderId,
                     String paymentKey, Instant approvedAt, String failureCode) {
        this.subscriptionProduct = subscriptionProduct;
        this.orderId = orderId;
        this.amount = subscriptionProduct.getPrice(); //금액을 사용자에게 받지 않음!!
        this.paymentKey = paymentKey;
        this.approvedAt = approvedAt;
        this.failureCode = failureCode;
    }

    //토스가 승인 응답을 준 경우
    public static Payment createPaid(SubscriptionProduct subscriptionProduct, String orderId,
                                      String paymentKey, Instant approvedAt) {
        return new Payment(subscriptionProduct, orderId, paymentKey, approvedAt, null);
    }

    //토스가 거절 응답을 줬거나, 결과를 몰라 조회했더니 결제가 없던 경우
    public static Payment createFailed(SubscriptionProduct subscriptionProduct, String orderId, String failureCode) {
        return new Payment(subscriptionProduct, orderId, null, null, failureCode);
    }

    //환불 기록. 결제 상태는 MemberPayment에서 바꿈
    public void cancel(Instant canceledAt, String reason) {
        this.canceledAt = canceledAt;
        this.cancelReason = reason;
    }
}
