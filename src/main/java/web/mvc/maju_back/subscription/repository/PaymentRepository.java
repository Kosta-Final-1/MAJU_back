package web.mvc.maju_back.subscription.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.subscription.domain.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    //같은 주문을 두 번 저장하지 않기 위해 확인
    boolean existsByOrderId(String orderId);
}
