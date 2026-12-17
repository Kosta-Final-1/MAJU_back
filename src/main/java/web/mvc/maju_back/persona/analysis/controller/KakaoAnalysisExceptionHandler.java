package web.mvc.maju_back.persona.analysis.controller;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.persona.analysis.exception.*;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = KakaoAnalysisController.class)
public class KakaoAnalysisExceptionHandler{

    // ===== 요청 형식이 잘못된 경우 → 400 =====
    @ExceptionHandler({
            MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class,
            EmptyKakaoFileException.class
    })
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return toErrorResponse(KakaoAnalysisErrorCode.INVALID_REQUEST);
    }

    // ===== 페르소나를 찾지 못한 경우 → 404 =====
    @ExceptionHandler(PersonaNotFoundException.class)
    public ResponseEntity<ApiError> handlePersonaNotFound() {
        return toErrorResponse(KakaoAnalysisErrorCode.PERSONA_NOT_FOUND);
    }

    // ===== 파일 인코딩이 잘못된 경우 → 422 =====
    @ExceptionHandler(InvalidFileEncodingException.class)
    public ResponseEntity<ApiError> handleInvalidEncoding() {
        return toErrorResponse(KakaoAnalysisErrorCode.INVALID_FILE_ENCODING);
    }

    // ===== 대화 메시지가 없는 경우 → 422 =====
    @ExceptionHandler(NoMessagesException.class)
    public ResponseEntity<ApiError> handleNoMessages() {
        return toErrorResponse(KakaoAnalysisErrorCode.NO_MESSAGES);
    }

    //토큰은 유효하지만 탈퇴했거나 비활성인 회원일때
    @ExceptionHandler(InactiveMemberException.class)
    public ResponseEntity<ApiError> handleInactiveMember() {
        return toErrorResponse(KakaoAnalysisErrorCode.UNAUTHORIZED);
    }

    //타인 정보 이용에 동의하지 않았을때
    @ExceptionHandler(ConsentRequiredException.class)
    public ResponseEntity<ApiError> handleConsentRequired() {
        return toErrorResponse(KakaoAnalysisErrorCode.CONSENT_REQUIRED);
    }

    //같은 페르소나에 진행 중인 분석이 있는데 또 요청했을때
    @ExceptionHandler(AnalysisInProgressException.class)
    public ResponseEntity<ApiError> handleInProgress() {
        return toErrorResponse(KakaoAnalysisErrorCode.ANALYSIS_IN_PROGRESS);
    }

    //화자에 대한 메시지가 아예 없을때
    @ExceptionHandler(SpeakerNotFoundException.class)
    public ResponseEntity<ApiError> handleSpeakerNotFound() {
        return toErrorResponse(KakaoAnalysisErrorCode.SPEAKER_NOT_FOUND);
    }

    //화자의 메시지가 10개 미만일때
    @ExceptionHandler(NotEnoughMessageException.class)
    public ResponseEntity<ApiError> handleNotEnoughMessages() {
        return toErrorResponse(KakaoAnalysisErrorCode.NOT_ENOUGH_MESSAGE);
    }

    //분석 스레드와 대기 큐가 모두 찼을때
    @ExceptionHandler(AnalysisBusyException.class)
    public ResponseEntity<ApiError> handleBusy() {
        return toErrorResponse(KakaoAnalysisErrorCode.ANALYSIS_BUSY);
    }

    //파일 크기를 5MB 초과했을때
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> handleFileTooLarge() {
        return toErrorResponse(KakaoAnalysisErrorCode.FILE_TOO_LARGE);
    }

    //분석 작업이 없거나 내 작업이 아닐때
    @ExceptionHandler(AnalysisJobNotFoundException.class)
    public ResponseEntity<ApiError> handleJobNotFound() {
        return toErrorResponse(KakaoAnalysisErrorCode.JOB_NOT_FOUND);
    }

    //===================헬퍼 메서드=================//
    private ResponseEntity<ApiError> toErrorResponse(KakaoAnalysisErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiError.of(errorCode.name(), errorCode.getMessage()));
    }

}
