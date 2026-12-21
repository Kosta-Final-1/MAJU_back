package web.mvc.maju_back.auth.controller;

import java.util.UUID;

import org.springframework.http.CacheControl;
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
import web.mvc.maju_back.auth.dto.EmailAvailabilityRequest;
import web.mvc.maju_back.auth.dto.EmailAvailabilityResponse;
import web.mvc.maju_back.auth.dto.LoginRequest;
import web.mvc.maju_back.auth.dto.LoginResponse;
import web.mvc.maju_back.auth.dto.SignupRequest;
import web.mvc.maju_back.auth.dto.SignupResponse;
import web.mvc.maju_back.auth.service.AuthService;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.security.JwtTokenService;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final LoginSessionService loginSessionService;

    @PostMapping("/email-availability")
    public ResponseEntity<EmailAvailabilityResponse> checkEmail(
            @Valid @RequestBody EmailAvailabilityRequest request
    ) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new EmailAvailabilityResponse(authService.isEmailAvailable(request.email())));
    }

    /** 로그인 요청을 검증하고, 발급된 토큰을 캐시하지 않도록 응답합니다. */
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(authService.login(request));
    }

    /** Access Token에 연결된 현재 로그인만 종료합니다. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt) {
        loginSessionService.revoke(Long.valueOf(jwt.getSubject()),
                UUID.fromString(jwt.getClaimAsString(JwtTokenService.SESSION_ID_CLAIM)));
        return ResponseEntity.noContent().build();
    }

    /** 가입 요청을 검증한 뒤 생성된 회원의 ID를 반환합니다. */
    @PostMapping("/signup")
    public ResponseEntity<SignupResponse> signup(@Valid @RequestBody SignupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.signup(request));
    }
}
