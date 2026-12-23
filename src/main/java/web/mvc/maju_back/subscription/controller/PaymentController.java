package web.mvc.maju_back.subscription.controller;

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

    //최근 순으로 전체를 내려줌
    @GetMapping
    public ResponseEntity<List<PaymentResponse>> getPayments(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(paymentService.getPayments(Long.valueOf(jwt.getSubject())));
    }
}
