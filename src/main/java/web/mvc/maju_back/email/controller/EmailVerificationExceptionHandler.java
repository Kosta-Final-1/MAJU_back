package web.mvc.maju_back.email.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import web.mvc.maju_back.auth.controller.AuthController;
import web.mvc.maju_back.auth.controller.PasswordResetController;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.email.exception.EmailVerificationException;

@RestControllerAdvice(assignableTypes = {PasswordResetController.class, AuthController.class, EmailVerificationController.class})
public class EmailVerificationExceptionHandler {

    @ExceptionHandler(EmailVerificationException.class)
    public ResponseEntity<ApiError> handle(EmailVerificationException failure) {
        var reason = failure.reason();
        HttpStatus status = switch (reason) {
            case VERIFICATION_RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
            case VERIFICATION_EXPIRED, VERIFICATION_TOKEN_EXPIRED -> HttpStatus.GONE;
            case VERIFICATION_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INVALID_VERIFICATION_CODE, INVALID_VERIFICATION_TOKEN -> HttpStatus.BAD_REQUEST;
        };
        String message = switch (reason) {
            case VERIFICATION_RATE_LIMITED -> "잠시 후 인증번호를 다시 요청해 주세요.";
            case VERIFICATION_EXPIRED -> "인증번호를 다시 발급받아 주세요.";
            case INVALID_VERIFICATION_CODE -> "인증번호가 일치하지 않습니다.";
            case INVALID_VERIFICATION_TOKEN, VERIFICATION_TOKEN_EXPIRED -> "이메일을 다시 인증해 주세요.";
            case VERIFICATION_UNAVAILABLE -> "이메일 인증을 일시적으로 사용할 수 없습니다.";
        };
        var response = ResponseEntity.status(status).cacheControl(CacheControl.noStore());
        if (status == HttpStatus.TOO_MANY_REQUESTS) {
            response.header(HttpHeaders.RETRY_AFTER, Long.toString(Math.max(1, failure.retryAfter().toSeconds())));
        }
        return response.body(ApiError.of(reason.name(), message));
    }
}
