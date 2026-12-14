package web.mvc.maju_back.chat.exception;


import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ChatErrorCode { // 채팅 오류 목록 (HTTP 상태, 안내 문구)

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 내용을 확인해 주세요."),
    PERSONA_NOT_FOUND(HttpStatus.NOT_FOUND, "페르소나를 찾을 수 없습니다."),
    PERSONA_INACTIVE(HttpStatus.CONFLICT,"사용할 수 없는 페르소나입니다.");

    private final HttpStatus httpStatus;
    private final String message;
}
