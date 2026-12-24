package web.mvc.maju_back.common.api;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import web.mvc.maju_back.auth.controller.AuthController;
import web.mvc.maju_back.auth.controller.PasswordResetController;
import web.mvc.maju_back.email.controller.EmailVerificationController;
import web.mvc.maju_back.member.controller.MemberController;

@RestControllerAdvice(assignableTypes = {PasswordResetController.class, AuthController.class, MemberController.class, EmailVerificationController.class})
public class InvalidRequestExceptionHandler {

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return ResponseEntity.badRequest().body(ApiError.of("INVALID_REQUEST", "요청 내용을 확인해 주세요."));
    }
}
