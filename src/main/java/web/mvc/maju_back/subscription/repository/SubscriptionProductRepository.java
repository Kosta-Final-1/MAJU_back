package web.mvc.maju_back.subscription.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.subscription.domain.SubscriptionProduct;

public interface SubscriptionProductRepository extends JpaRepository<SubscriptionProduct, Long> {
}
