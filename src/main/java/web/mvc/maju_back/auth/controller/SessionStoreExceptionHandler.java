package web.mvc.maju_back.auth.controller;

import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import web.mvc.maju_back.auth.exception.SessionStoreUnavailableException;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.member.controller.MemberController;

@RestControllerAdvice(assignableTypes = {PasswordResetController.class, AuthController.class, MemberController.class})
public class SessionStoreExceptionHandler {

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<ApiError> memberBusy() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiError.of("AUTH_MEMBER_BUSY", "회원 정보 처리 중입니다. 잠시 후 다시 시도해 주세요."));
    }

    @ExceptionHandler(SessionStoreUnavailableException.class)
    public ResponseEntity<ApiError> unavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiError.sessionStoreUnavailable());
    }
}
