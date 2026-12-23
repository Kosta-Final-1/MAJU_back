package web.mvc.maju_back.email.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import web.mvc.maju_back.email.service.EmailVerificationService;
import web.mvc.maju_back.email.service.SignupEmailService;
import web.mvc.maju_back.email.dto.EmailVerificationRequest;
import web.mvc.maju_back.email.dto.EmailVerificationResponse;
import web.mvc.maju_back.email.dto.EmailVerificationConfirmRequest;
import web.mvc.maju_back.email.dto.EmailVerificationConfirmResponse;

@RestController
@RequestMapping("/api/auth/email-verifications")
@RequiredArgsConstructor
public class EmailVerificationController {

    private final EmailVerificationService verification;
    private final SignupEmailService signup;

    @PostMapping
    public ResponseEntity<EmailVerificationResponse> issue(
            @Valid @RequestBody EmailVerificationRequest request, HttpServletRequest http) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(signup.requestSignupCode(request.email(), http.getRemoteAddr()));
    }

    @PostMapping("/confirm")
    public ResponseEntity<EmailVerificationConfirmResponse> confirm(
            @Valid @RequestBody EmailVerificationConfirmRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(verification.confirm(request.email(), request.verificationId(), request.verificationCode()));
    }
}
