package web.mvc.maju_back.subscription.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.dto.SubscriptionMeResponse;
import web.mvc.maju_back.subscription.dto.SubscriptionPrepareRequest;
import web.mvc.maju_back.subscription.dto.SubscriptionCreateResponse;
import web.mvc.maju_back.subscription.dto.SubscriptionCreateRequest;
import web.mvc.maju_back.subscription.service.SubscriptionPrepareService;
import web.mvc.maju_back.subscription.service.SubscriptionCreateOutcome;
import web.mvc.maju_back.subscription.service.SubscriptionLifecycleService;
import web.mvc.maju_back.subscription.service.SubscriptionQueryService;

@RestController
@RequestMapping("/api/subscriptions")
@RequiredArgsConstructor
public class SubscriptionController {

    private final SubscriptionPrepareService subscriptionPrepareService;
    private final SubscriptionQueryService subscriptionQueryService;
    private final SubscriptionLifecycleService subscriptionLifecycleService;

    //카드 등록 준비하기 -> 회원마다 구독 줄이 하나이므로 회원 ID는 토큰에서 꺼낸다
    @PostMapping("/prepare")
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

    //구독 해지 -> 이용 기간까지는 혜택 유지
    @PostMapping("/me/cancel")
    public ResponseEntity<Void> cancel(@AuthenticationPrincipal Jwt jwt) {
        subscriptionLifecycleService.cancel(Long.valueOf(jwt.getSubject()));
        return ResponseEntity.ok().build();
    }

    //내 구독 상태 조회 -> 무료 회원도 200과 FREE로 응답
    @GetMapping("/me")
    public ResponseEntity<SubscriptionMeResponse> getMySubscription(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(subscriptionQueryService.getMySubscription(Long.valueOf(jwt.getSubject())));
    }
}
