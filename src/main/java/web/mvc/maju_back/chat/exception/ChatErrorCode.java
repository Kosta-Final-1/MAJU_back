package web.mvc.maju_back.chat.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

/** 채팅 도메인의 오류 코드(enum 이름)·HTTP 상태·메시지를 한곳에 모읍니다. */
@Getter
@RequiredArgsConstructor
public enum ChatErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 내용을 확인해 주세요."),
    INVALID_CURSOR(HttpStatus.BAD_REQUEST, "잘못된 커서입니다."),
    INVALID_MESSAGE_POSITION(HttpStatus.BAD_REQUEST, "기준 메시지 번호가 이 방에 속하지 않습니다"),
    PERSONA_NOT_FOUND(HttpStatus.NOT_FOUND, "페르소나를 찾을 수 없습니다."),
    PERSONA_INACTIVE(HttpStatus.CONFLICT,"사용할 수 없는 페르소나입니다."),
    // 없는 방과 남의 방, 삭제·비활성 방을 구분하지 않아 방의 존재 여부가 드러나지 않게 합니다.
    CHAT_ROOM_NOT_FOUND(HttpStatus.NOT_FOUND, "채팅방을 찾을 수 없습니다."),
    // 다른 방의 메시지나 USER가 아닌 메시지도 같은 404로 답합니다.
    CHAT_MESSAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "메시지를 찾을 수 없습니다."),
    CHAT_ROOM_INACTIVE(HttpStatus.CONFLICT, "사용할 수 없는 채팅방입니다."),
    IDEMPOTENCY_CONFLICT(HttpStatus.CONFLICT, "같은 요청 번호로 다른 내용이 전송되었습니다."),
    NOT_AI_MESSAGE(HttpStatus.CONFLICT, "페르소나 답변 메시지가 아닙니다."),
    NOT_LAST_AI_MESSAGE(HttpStatus.CONFLICT, "마지막 완료 답변에만 사용할 수 있습니다."),
    CANDIDATE_MISMATCH(HttpStatus.CONFLICT, "이 답변의 후보가 아닙니다."),
    MESSAGE_DELETE_NOT_ALLOWED(HttpStatus.CONFLICT, "삭제할 수 없는 메시지입니다."),
    MESSAGE_NOT_RETRYABLE(HttpStatus.CONFLICT, "다시 처리할 수 없는 메시지입니다."),
    INVALID_READ_POSITION(HttpStatus.BAD_REQUEST, "읽음 위치가 올바르지 않습니다."),
    INVALID_QUERY(HttpStatus.BAD_REQUEST, "검색어가 올바르지 않습니다."),
    UNSUPPORTED_MESSAGE_TYPE(HttpStatus.UNPROCESSABLE_ENTITY, "지원하지 않는 메시지 종류입니다."),
    LLM_OUTPUT_INVALID(HttpStatus.BAD_GATEWAY, "답변 후보를 만들지 못했습니다. 잠시 후 다시 시도해 주세요."),
    CHAT_REPLY_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "답장을 만들지 못했습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus httpStatus;
    private final String message;
}
