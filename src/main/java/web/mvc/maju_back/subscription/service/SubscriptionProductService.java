package web.mvc.maju_back.subscription.service;

import web.mvc.maju_back.subscription.dto.SubscriptionProductResponse;

import java.util.List;

public interface SubscriptionProductService {
    //구독 상품 목록 조회
    List<SubscriptionProductResponse> getProducts();
}
