package web.mvc.maju_back.subscription.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import web.mvc.maju_back.subscription.dto.SubscriptionProductResponse;

import java.util.List;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(SubscriptionProductServiceImpl.class)
class SubscriptionProductServiceTest {

    @Autowired
    private SubscriptionProductService subscriptionProductService;
    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("상품을 등록한 순서대로 조회한다")
    void getProducts() {
        //상품은 앱에서 만들지 않고 SQL로 넣으므로 테스트도 SQL로 넣는다.
        entityManager.createNativeQuery("""
                INSERT INTO subscription_products (name, price, period_months, persona_limit)
                VALUES ('월간구독', 9900, 1, 5),
                       ('연간구독', 99000, 12, 5)
                """).executeUpdate();

        List<SubscriptionProductResponse> products = subscriptionProductService.getProducts();

        assertEquals(2, products.size());
        assertEquals("월간구독", products.get(0).productName());
        assertEquals(9900L, products.get(0).price());
        assertEquals(12, products.get(1).periodMonths());
    }
}
