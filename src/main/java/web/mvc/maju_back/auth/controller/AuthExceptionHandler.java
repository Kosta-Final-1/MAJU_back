package web.mvc.maju_back.auth.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import web.mvc.maju_back.auth.exception.DuplicateEmailException;
import web.mvc.maju_back.auth.exception.InvalidTimezoneException;

@RestControllerAdvice(assignableTypes = AuthController.class)
public class AuthExceptionHandler {

    /** 인증 실패의 상세 사유를 숨기고 공통 401 응답을 반환합니다. */
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ErrorResponse> handleInvalidCredentials() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ErrorResponse("INVALID_CREDENTIALS"));
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<ErrorResponse> handleDuplicateEmail() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse("DUPLICATE_EMAIL"));
    }

    @ExceptionHandler(InvalidTimezoneException.class)
    public ResponseEntity<ErrorResponse> handleInvalidTimezone() {
        return ResponseEntity.badRequest().body(new ErrorResponse("INVALID_TIMEZONE"));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> handleInvalidRequest() {
        return ResponseEntity.badRequest().body(new ErrorResponse("INVALID_REQUEST"));
    }

    public record ErrorResponse(String code) {
    }
}
