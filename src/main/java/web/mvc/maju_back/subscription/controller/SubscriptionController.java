package web.mvc.maju_back.subscription.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.dto.SubscriptionPrepareRequest;
import web.mvc.maju_back.subscription.dto.SubscriptionCreateResponse;
import web.mvc.maju_back.subscription.dto.SubscriptionCreateRequest;
import web.mvc.maju_back.subscription.service.SubscriptionPrepareService;
import web.mvc.maju_back.subscription.service.SubscriptionCreateOutcome;

@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionPrepareService subscriptionPrepareService;

    //카드 등록 준비하기 -> 회원마다 구독 줄이 하나이므로 회원 ID는 토큰에서 꺼낸다
    @PostMapping("/checkout")
    public ResponseEntity<SubscriptionCreateResponse> checkout(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SubscriptionPrepareRequest request)
    {
        return ResponseEntity.ok(subscriptionPrepareService.prepare(Long.valueOf(jwt.getSubject()), request));
    }

    //구독 시작 -> 결제 확정하지 못하면 202로 응답
    @PostMapping
    public ResponseEntity<Void> createSubscription(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SubscriptionCreateRequest request) {
        var outcome =
                subscriptionPrepareService.createSubscription(Long.valueOf(jwt.getSubject()), request);
        var status = outcome == SubscriptionCreateOutcome.CREATED ? HttpStatus.CREATED : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status).build();
    }
}
