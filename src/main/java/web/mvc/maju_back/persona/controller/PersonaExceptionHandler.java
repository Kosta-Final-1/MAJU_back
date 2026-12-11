package web.mvc.maju_back.persona.controller;

import org.springframework.core.Ordered;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaCategoryNotFoundException;
import web.mvc.maju_back.persona.exception.PersonaDraftNotFoundException;
import web.mvc.maju_back.persona.exception.PersonaErrorCode;

// 다른 도메인 컨트롤러의 오류 응답에 영향을 주지 않도록 페르소나 컨트롤러로 범위를 제한
@RestControllerAdvice(assignableTypes = {PersonaCategoryController.class, PersonaController.class})
public class PersonaExceptionHandler implements Ordered {

    /** 페르소나 요청의 타입 변환 예외를 전역 이미지 예외 처리기보다 먼저 처리합니다. */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    /**
     * 본문 검증과 JSON 파싱 오류에 공통 응답을 반환합니다.
     */
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return toErrorResponse(PersonaErrorCode.INVALID_REQUEST);
    }

    /** 경로 ID를 숫자로 변환할 수 없으면 페르소나의 표준 입력 오류를 반환합니다. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleInvalidPathId() {
        return handleInvalidRequest();
    }

    @ExceptionHandler(PersonaCategoryNotFoundException.class)
    public ResponseEntity<ApiError> handlePersonaCategoryNotFound() {
        return toErrorResponse(PersonaErrorCode.PERSONA_CATEGORY_NOT_FOUND);
    }

    /** 접근할 수 없는 초안에 같은 404 응답을 반환해 다른 회원의 초안 존재 여부가 드러나지 않도록 합니다. */
    @ExceptionHandler(PersonaDraftNotFoundException.class)
    public ResponseEntity<ApiError> handlePersonaDraftNotFound() {
        return toErrorResponse(PersonaErrorCode.PERSONA_DRAFT_NOT_FOUND);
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
