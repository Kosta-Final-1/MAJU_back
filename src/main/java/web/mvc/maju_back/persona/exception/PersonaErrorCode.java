package web.mvc.maju_back.persona.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 오류 코드(enum 이름)·HTTP 상태·사용자 메시지를 한곳에 모아 핸들러에서 문자열을 직접 쓰지 않게 한다. */
@Getter
@RequiredArgsConstructor
public enum PersonaErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 내용을 확인해 주세요."),
    PERSONA_CATEGORY_NOT_FOUND(HttpStatus.BAD_REQUEST, "존재하지 않거나 사용할 수 없는 카테고리입니다."),
    // 다른 회원 소유, 만료, 상태 변경 등으로 이어 쓸 수 없는 경우에 공통으로 사용합니다.
    PERSONA_DRAFT_NOT_FOUND(HttpStatus.NOT_FOUND, "이어 쓸 수 있는 초안을 찾을 수 없습니다."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "유효한 Access Token이 필요합니다.");

    private final HttpStatus httpStatus;
    private final String message;
}
