package web.mvc.maju_back.subscription.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "subscription_products")
@Getter
@NoArgsConstructor
public class SubscriptionProduct {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false) //상품 이름
    private String name;

    @Column(name = "price", nullable = false)
    private Long price;

    @Column(name = "period_months", nullable = false) //결제 주기(개월)
    private int periodMonths;

    @Column(name = "persona_limit", nullable = false) //만들 수 있는 페르소나 수
    private int personaLimit;
}
