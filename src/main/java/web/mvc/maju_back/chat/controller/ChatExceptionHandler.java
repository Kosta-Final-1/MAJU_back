package web.mvc.maju_back.chat.controller;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import web.mvc.maju_back.chat.exception.*;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;

// 다른 도메인의 오류 응답에 영향을 주지 않도록 chat 패키지의 컨트롤러로 범위를 제한합니다.
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "web.mvc.maju_back.chat")
public class ChatExceptionHandler {

    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class,
            MethodArgumentNotValidException.class})
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return toErrorResponse(ChatErrorCode.INVALID_REQUEST);
    }

    /**
     * 없는 방과 남의 방, 삭제·비활성 방에 똑같이 404로 답해 방의 존재 여부가 드러나지 않게 합니다.
     */
    @ExceptionHandler(ChatRoomNotFoundException.class)
    public ResponseEntity<ApiError> handleChatRoomNotFound() {
        return toErrorResponse(ChatErrorCode.CHAT_ROOM_NOT_FOUND);
    }

    /**
     * 질문 메시지가 해당 방의 USER 메시지가 아니면 404로 답합니다.
     */
    @ExceptionHandler(ChatMessageNotFoundException.class)
    public ResponseEntity<ApiError> handleChatMessageNotFound() {
        return toErrorResponse(ChatErrorCode.CHAT_MESSAGE_NOT_FOUND);
    }

    // 없는 페르소나, 남의 페르소나, 삭제된 페르소나는 404로 답합니다.
    @ExceptionHandler(PersonaNotFoundException.class)
    public ResponseEntity<ApiError> handlePersonaNotFound() {
        return toErrorResponse(ChatErrorCode.PERSONA_NOT_FOUND);
    }

    // 페르소나가 ACTIVE 상태가 아니면(만드는 중이거나 비활성) 409로 답합니다.
    @ExceptionHandler(PersonaInactiveException.class)
    public ResponseEntity<ApiError> handlePersonaInactive() {
        return toErrorResponse(ChatErrorCode.PERSONA_INACTIVE);
    }

    // 커서 형식이 올바르지 않으면 400으로 답합니다.
    @ExceptionHandler(InvalidCursorException.class)
    public ResponseEntity<ApiError> handleInvalidCursor() {
        return toErrorResponse(ChatErrorCode.INVALID_CURSOR);
    }

    // 오류 코드의 HTTP 상태와 enum 이름·메시지로 공통 오류 응답을 만듭니다.
    private ResponseEntity<ApiError> toErrorResponse(ChatErrorCode errorCode) {
        return ResponseEntity.status(errorCode.getHttpStatus())
                .body(ApiError.of(errorCode.name(), errorCode.getMessage()));
    }

    // 기준 메시지 번호가 잘못됐으면(숫자가 아님, 다른 방의 메시지) 400으로 답합니다.
    @ExceptionHandler(InvalidMessagePositionException.class)
    public ResponseEntity<ApiError> handleInvalidMessagePosition() {
        return toErrorResponse(ChatErrorCode.INVALID_MESSAGE_POSITION);
    }

    @ExceptionHandler(UnsupportedMessageTypeException.class)
    public ResponseEntity<ApiError> handleUnsupportedMessageType() {
        return toErrorResponse(ChatErrorCode.UNSUPPORTED_MESSAGE_TYPE);
    }

    @ExceptionHandler(InvalidMessageRequestException.class)
    public ResponseEntity<ApiError> handleInvalidMessageRequest() {
        return toErrorResponse(ChatErrorCode.INVALID_REQUEST);
    }

    @ExceptionHandler(ChatRoomInactiveException.class)
    public ResponseEntity<ApiError> handleChatRoomInactive() {
        return toErrorResponse(ChatErrorCode.CHAT_ROOM_INACTIVE);
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ApiError> handleIdempotencyConflict() {
        return toErrorResponse(ChatErrorCode.IDEMPOTENCY_CONFLICT);
    }

    @ExceptionHandler(NotAiMessageException.class)
    public ResponseEntity<ApiError> handleNotAiMessage() {
        return toErrorResponse(ChatErrorCode.NOT_AI_MESSAGE);
    }

    @ExceptionHandler(NotLastAiMessageException.class)
    public ResponseEntity<ApiError> handleNotLastAiMessage() {
        return toErrorResponse(ChatErrorCode.NOT_LAST_AI_MESSAGE);
    }

    // AI 호출이 실패했거나 쓸 수 있는 후보가 없으면 502로 답합니다.
    @ExceptionHandler(LlmOutputInvalidException.class)
    public ResponseEntity<ApiError> handleLlmOutputInvalid() {
        return toErrorResponse(ChatErrorCode.LLM_OUTPUT_INVALID);
    }

    @ExceptionHandler(CandidateMismatchException.class)
    public ResponseEntity<ApiError> handleCandidateMismatch() {
        return toErrorResponse(ChatErrorCode.CANDIDATE_MISMATCH);
    }

    @ExceptionHandler(MessageDeleteNotAllowedException.class)
    public ResponseEntity<ApiError> handleMessageDeleteNotAllowed() {
        return toErrorResponse(ChatErrorCode.MESSAGE_DELETE_NOT_ALLOWED);
    }

    @ExceptionHandler(MessageNotRetryableException.class)
    public ResponseEntity<ApiError> handleMessageNotRetryable() {
        return toErrorResponse(ChatErrorCode.MESSAGE_NOT_RETRYABLE);
    }

    @ExceptionHandler(InvalidReadPositionException.class)
    public ResponseEntity<ApiError> handleInvalidReadPosition() {
        return toErrorResponse(ChatErrorCode.INVALID_READ_POSITION);
    }

    @ExceptionHandler(InvalidQueryException.class)
    public ResponseEntity<ApiError> handleInvalidQuery() {
        return toErrorResponse(ChatErrorCode.INVALID_QUERY);
    }

    @ExceptionHandler(ChatReplyFailedException.class)
    public ResponseEntity<ApiError> handleChatReplyFailed() {
        return toErrorResponse(ChatErrorCode.CHAT_REPLY_FAILED);
    }

}
