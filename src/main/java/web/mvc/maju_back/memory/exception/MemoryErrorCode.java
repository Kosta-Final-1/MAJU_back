package web.mvc.maju_back.memory.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum MemoryErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 내용을 확인해 주세요."),
    INVALID_YEAR(HttpStatus.BAD_REQUEST, "연도는 숫자와 '오래전/먼 훗날' 중 하나만 선택해 주세요."),
    INVALID_MONTH(HttpStatus.BAD_REQUEST, "월은 숫자와 계절 중 하나만 선택해 주세요."),
    INVALID_DATE(HttpStatus.BAD_REQUEST, "존재하지 않는 날짜입니다."),
    PERSONA_NOT_FOUND(HttpStatus.NOT_FOUND, "페르소나를 찾을 수 없습니다."),
    MEMORY_NOT_FOUND(HttpStatus.NOT_FOUND, "기억을 찾을 수 없습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "유효한 Access Token이 필요합니다.");

    private final HttpStatus httpStatus;
    private final String message;
}
