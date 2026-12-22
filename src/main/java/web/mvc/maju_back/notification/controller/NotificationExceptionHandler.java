package web.mvc.maju_back.notification.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.notification.exception.NotificationErrorCode;
import web.mvc.maju_back.notification.exception.PushDeviceConflictException;

// 다른 도메인 컨트롤러의 오류 응답에 영향을 주지 않도록 알림 컨트롤러로 범위를 제한한다.
@RestControllerAdvice(assignableTypes = PushDeviceController.class)
public class NotificationExceptionHandler {

    /** 토큰이 비었거나 너무 길거나, 본문이 JSON이 아니면 같은 400으로 답한다. */
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return toErrorResponse(NotificationErrorCode.INVALID_REQUEST);
    }

    /** 같은 토큰이 동시에 등록돼 겹치면 409로 답한다. 프론트는 다음에 앱을 켤 때 다시 등록하면 된다. */
    @ExceptionHandler(PushDeviceConflictException.class)
    public ResponseEntity<ApiError> handleConflict() {
        return toErrorResponse(NotificationErrorCode.PUSH_DEVICE_CONFLICT);
    }

    private ResponseEntity<ApiError> toErrorResponse(NotificationErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiError.of(errorCode.name(), errorCode.getMessage()));
    }
}
