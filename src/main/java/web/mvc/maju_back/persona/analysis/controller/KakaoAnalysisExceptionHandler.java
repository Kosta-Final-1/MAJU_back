package web.mvc.maju_back.persona.analysis.controller;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.persona.analysis.exception.*;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = KakaoAnalysisController.class)
public class KakaoAnalysisExceptionHandler{

    @ExceptionHandler({
            MissingServletRequestPartException.class,
            MethodArgumentTypeMismatchException.class,
            EmptyKakaoFileException.class
    })
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return toErrorResponse(KakaoAnalysisErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(PersonaNotFoundException.class)
    public ResponseEntity<ApiError> handlePersonaNotFound() {
        return toErrorResponse(KakaoAnalysisErrorCode.PERSONA_NOT_FOUND);
    }

    @ExceptionHandler(InvalidFileEncodingException.class)
    public ResponseEntity<ApiError> handleInvalidEncoding() {
        return toErrorResponse(KakaoAnalysisErrorCode.INVALID_FILE_ENCODING);
    }

    @ExceptionHandler(NoMessagesException.class)
    public ResponseEntity<ApiError> handleNoMessages() {
        return toErrorResponse(KakaoAnalysisErrorCode.NO_MESSAGES);
    }

    //===================헬퍼 메서드=================//
    private ResponseEntity<ApiError> toErrorResponse(KakaoAnalysisErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiError.of(errorCode.name(), errorCode.getMessage()));
    }

}
