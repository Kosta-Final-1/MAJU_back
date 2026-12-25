package web.mvc.maju_back.subscription.repository;

import web.mvc.maju_back.subscription.domain.constant.PaymentStatus;
import java.util.Optional;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.subscription.domain.MemberPayment;

public interface MemberPaymentRepository extends JpaRepository<MemberPayment, Long> {

    //본인의 결제만 찾기 위해 회원 id를 함께 확인
    Optional<MemberPayment> findByPaymentIdAndMemberId(Long paymentId, Long memberId);

    //실패를 뺀 가장 최근 결제
    Optional<MemberPayment> findFirstByMemberIdAndStatusNotOrderByIdDesc(Long memberId, PaymentStatus status);

    //최근 순으로 전체를 내려줌
    @Query("""
            select mp from MemberPayment mp
            join fetch mp.payment p
            join fetch p.subscriptionProduct
            where mp.member.id = :memberId
            order by mp.id desc
            """)
    List<MemberPayment> findByMemberIdWithPayment(@Param("memberId") Long memberId);
}
