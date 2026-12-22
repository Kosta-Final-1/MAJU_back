package web.mvc.maju_back.subscription.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import web.mvc.maju_back.subscription.dto.SubscriptionProductResponse;
import web.mvc.maju_back.subscription.service.SubscriptionProductService;

import java.util.List;

@RestController
@RequestMapping("/api/subscription-products")
@RequiredArgsConstructor
public class SubscriptionProductController {
    private final SubscriptionProductService subscriptionProductService;

    //구독 상품 목록 조회
    @GetMapping
    public ResponseEntity<List<SubscriptionProductResponse>> getProducts() {
        return ResponseEntity.ok(subscriptionProductService.getProducts());
    }
}
