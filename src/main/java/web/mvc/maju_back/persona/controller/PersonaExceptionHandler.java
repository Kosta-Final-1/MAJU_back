package web.mvc.maju_back.persona.controller;

import org.springframework.core.Ordered;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.persona.analysis.exception.AnalysisJobNotFoundException;
import web.mvc.maju_back.persona.exception.AnalysisNotCompletedException;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaDraftNotFoundException;
import web.mvc.maju_back.persona.exception.PersonaErrorCode;
import web.mvc.maju_back.persona.exception.PersonaLimitExceededException;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.exception.PersonaSettingsTooLongException;
import web.mvc.maju_back.persona.exception.PreviewGenerationFailedException;

// 다른 도메인 컨트롤러의 오류 응답에 영향을 주지 않도록 페르소나 컨트롤러로 범위를 제한
@RestControllerAdvice(assignableTypes = {PersonaCategoryController.class, PersonaController.class,
        PersonaImageController.class, PersonaAlbumController.class})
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

    /** 접근할 수 없는 초안에 같은 404 응답을 반환해 다른 회원의 초안 존재 여부가 드러나지 않도록 합니다. */
    @ExceptionHandler(PersonaDraftNotFoundException.class)
    public ResponseEntity<ApiError> handlePersonaDraftNotFound() {
        return toErrorResponse(PersonaErrorCode.PERSONA_DRAFT_NOT_FOUND);
    }

    /** 없는 페르소나와 남의 페르소나에 똑같이 404로 답해서, 그런 페르소나가 있는지 알 수 없게 한다. */
    @ExceptionHandler(PersonaNotFoundException.class)
    public ResponseEntity<ApiError> handlePersonaNotFound() {
        return toErrorResponse(PersonaErrorCode.PERSONA_NOT_FOUND);
    }

    @ExceptionHandler(PersonaLimitExceededException.class)
    public ResponseEntity<ApiError> handlePersonaLimitExceeded() {
        return toErrorResponse(PersonaErrorCode.PERSONA_LIMIT_EXCEEDED);
    }

    /**
     * 탈퇴와 생성이 겹쳐 회원이 비활성이면 세션 만료와 같은 401로 응답
     */
    @ExceptionHandler(InactiveMemberException.class)
    public ResponseEntity<ApiError> handleInactiveMember() {
        return toErrorResponse(PersonaErrorCode.UNAUTHORIZED);
    }

    /** 없는 분석 작업과 남의 분석 작업에 똑같이 404로 답합니다. */
    @ExceptionHandler(AnalysisJobNotFoundException.class)
    public ResponseEntity<ApiError> handleAnalysisJobNotFound() {
        return toErrorResponse(PersonaErrorCode.JOB_NOT_FOUND);
    }

    @ExceptionHandler(AnalysisNotCompletedException.class)
    public ResponseEntity<ApiError> handleAnalysisNotCompleted() {
        return toErrorResponse(PersonaErrorCode.ANALYSIS_NOT_COMPLETED);
    }

    /** 의견 반영 결과가 저장 가능한 길이를 넘으면 초안을 바꾸지 않고 400으로 알린다. */
    @ExceptionHandler(PersonaSettingsTooLongException.class)
    public ResponseEntity<ApiError> handlePersonaSettingsTooLong() {
        return toErrorResponse(PersonaErrorCode.PERSONA_SETTINGS_TOO_LONG);
    }

    @ExceptionHandler(PreviewGenerationFailedException.class)
    public ResponseEntity<ApiError> handlePreviewGenerationFailed() {
        return toErrorResponse(PersonaErrorCode.PREVIEW_GENERATION_FAILED);
    }

    private ResponseEntity<ApiError> toErrorResponse(PersonaErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiError.of(errorCode.name(), errorCode.getMessage()));
    }
}
