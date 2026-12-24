package web.mvc.maju_back.subscription.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.subscription.domain.constant.PaymentStatus;

//누구의 결제인지. 결제 한 건에 한 줄
@Entity
@Table(name = "member_payments")
@Getter
@NoArgsConstructor
public class MemberPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY) //회원 한 명에 결제는 여러 건
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @OneToOne(fetch = FetchType.LAZY) //결제 한 건에 한 줄
    @JoinColumn(name = "payment_id", nullable = false, unique = true)
    private Payment payment;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false) //결제 상태는 여기에만 둔다
    private PaymentStatus status;

    //생성자
    private MemberPayment(Member member, Payment payment, PaymentStatus status) {
        this.member = member;
        this.payment = payment;
        this.status = status;
    }

    //결제를 만들 때 같은 트랜잭션에서 함께 만듦. 상태는 결제 결과를 보고 넘김
    public static MemberPayment create(Member member, Payment payment, PaymentStatus status) {
        return new MemberPayment(member, payment, status);
    }

    public void cancel() {
        this.status = PaymentStatus.CANCELED;
    }
}
