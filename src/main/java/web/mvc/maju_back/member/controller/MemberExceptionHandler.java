package web.mvc.maju_back.member.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import web.mvc.maju_back.auth.exception.InvalidSessionException;
import web.mvc.maju_back.common.api.ApiError;

@RestControllerAdvice(assignableTypes = MemberController.class)
public class MemberExceptionHandler {

    @ExceptionHandler(InvalidSessionException.class)
    public ResponseEntity<ApiError> handleInvalidSession() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiError.unauthorized());
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiError> handleIncorrectCurrentPassword() {
        return ResponseEntity.badRequest()
                .body(ApiError.of("INVALID_CURRENT_PASSWORD", "현재 비밀번호를 확인해 주세요."));
    }
}
