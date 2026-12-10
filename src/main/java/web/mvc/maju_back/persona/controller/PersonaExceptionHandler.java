package web.mvc.maju_back.persona.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaCategoryNotFoundException;
import web.mvc.maju_back.persona.exception.PersonaErrorCode;

// 다른 도메인 컨트롤러의 오류 응답에 영향을 주지 않도록 페르소나 컨트롤러로 범위를 제한
@RestControllerAdvice(assignableTypes = {PersonaCategoryController.class, PersonaController.class})
public class PersonaExceptionHandler {

    /**
     * 입력검증, JSON 파싱 에러 처리
     */
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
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
