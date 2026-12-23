package web.mvc.maju_back.auth.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import web.mvc.maju_back.auth.exception.DuplicateEmailException;
import web.mvc.maju_back.auth.exception.LoginFailedException;
import web.mvc.maju_back.auth.exception.SessionStoreUnavailableException;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.email.controller.EmailVerificationController;

@RestControllerAdvice(assignableTypes = {AuthController.class, EmailVerificationController.class})
public class AuthExceptionHandler {

    /** 인증 실패의 상세 사유를 숨기고 공통 401 응답을 반환합니다. */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiError> handleInvalidCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiError.of("INVALID_CREDENTIALS", "이메일 또는 비밀번호를 확인해 주세요."));
    }

    @ExceptionHandler(LoginFailedException.class)
    public ResponseEntity<ApiError> handleLoginFailure(LoginFailedException failure) {
        String code = failure.getCause() instanceof SessionStoreUnavailableException
                ? "AUTH_SESSION_STORE_UNAVAILABLE" : "LOGIN_FAILED";
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiError.of(code, "로그인에 실패했습니다. 잠시 후 다시 로그인해 주세요."));
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<ApiError> handleDuplicateEmail() {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.of("DUPLICATE_EMAIL", "이미 사용 중인 이메일입니다."));
    }
}
