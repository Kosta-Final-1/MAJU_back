package web.mvc.maju_back.subscription.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.subscription.domain.MemberPayment;

public interface MemberPaymentRepository extends JpaRepository<MemberPayment, Long> {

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
