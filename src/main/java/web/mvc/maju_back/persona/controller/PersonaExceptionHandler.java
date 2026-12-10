package web.mvc.maju_back.persona.controller;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaCategoryNotFoundException;
import web.mvc.maju_back.persona.exception.PersonaErrorCode;

// 다른 도메인 컨트롤러의 오류 응답에 영향을 주지 않도록 페르소나 컨트롤러로 범위를 제한
// 전역 ImageExceptionHandler가 타입 변환 예외를 먼저 잡아 다시 던지면 이 핸들러까지 오지 않으므로 우선 순위를 높인다
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {PersonaCategoryController.class, PersonaController.class})
public class PersonaExceptionHandler {

    /**
     * 입력검증, JSON 파싱, 헤더 형식(Idempotency-Key) 에러 처리
     */
    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return toErrorResponse(PersonaErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(PersonaCategoryNotFoundException.class)
    public ResponseEntity<ApiError> handlePersonaCategoryNotFound() {
        return toErrorResponse(PersonaErrorCode.PERSONA_CATEGORY_NOT_FOUND);
    }

    /**
     * 탈퇴와 생성이 겹쳐 회원이 비활성이면 세션 만료와 같은 401로 응답
     */
    @ExceptionHandler(InactiveMemberException.class)
    public ResponseEntity<ApiError> handleInactiveMember() {
        return toErrorResponse(PersonaErrorCode.UNAUTHORIZED);
    }

    private ResponseEntity<ApiError> toErrorResponse(PersonaErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiError.of(errorCode.name(), errorCode.getMessage()));
    }
}
