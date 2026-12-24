package web.mvc.maju_back.subscription.controller;

import web.mvc.maju_back.subscription.service.PaymentRefundService;
import web.mvc.maju_back.subscription.dto.RefundRequest;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import jakarta.validation.Valid;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.dto.PaymentResponse;
import web.mvc.maju_back.subscription.service.PaymentService;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentRefundService paymentRefundService;

    //최근 순으로 전체를 내려줌
    @GetMapping
    public ResponseEntity<List<PaymentResponse>> getPayments(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(paymentService.getPayments(Long.valueOf(jwt.getSubject())));
    }

    //승인 후 7일 이내의 최근 결제를 전액 환불
    @PostMapping("/{paymentId}/refund")
    public ResponseEntity<Void> refund(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("paymentId") Long paymentId,
            @Valid @RequestBody RefundRequest request) {
        paymentRefundService.refund(Long.valueOf(jwt.getSubject()), paymentId, request.reason());
        return ResponseEntity.ok().build();
    }
}
