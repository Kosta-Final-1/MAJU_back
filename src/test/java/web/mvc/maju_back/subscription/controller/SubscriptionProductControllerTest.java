package web.mvc.maju_back.subscription.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import web.mvc.maju_back.subscription.dto.SubscriptionProductResponse;
import web.mvc.maju_back.subscription.service.SubscriptionProductService;

@ExtendWith(MockitoExtension.class)
class SubscriptionProductControllerTest {

    @Mock //가짜 서비스
    private SubscriptionProductService subscriptionProductService;
    @InjectMocks
    private SubscriptionProductController subscriptionProductController;

    @Test
    @DisplayName("상품 목록 조회 응답은 200과 서비스가 준 목록")
    void getProducts() {
        var products = List.of(new SubscriptionProductResponse(1L, "월간구독", 9900L, 1, 5));
        when(subscriptionProductService.getProducts()).thenReturn(products);

        var response = subscriptionProductController.getProducts();

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(products, response.getBody());
    }
}
