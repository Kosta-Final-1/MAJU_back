package web.mvc.maju_back.persona.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 오류 코드(enum 이름)·HTTP 상태·사용자 메시지를 한곳에 모아 핸들러에서 문자열을 직접 쓰지 않게 한다. */
@Getter
@RequiredArgsConstructor
public enum PersonaErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 내용을 확인해 주세요."),
    // 예시 대화 의견을 반영해 합친 성격·말투·배경이 1000자를 넘어 저장하지 않은 경우
    PERSONA_SETTINGS_TOO_LONG(HttpStatus.BAD_REQUEST, "설정이 너무 길어 의견을 반영하지 못했습니다. 말투 메모나 배경을 줄여 주세요."),
    PERSONA_NOT_FOUND(HttpStatus.NOT_FOUND, "페르소나를 찾을 수 없습니다."),
    // 다른 회원 소유, 만료, 상태 변경 등으로 이어 쓸 수 없는 경우에 공통으로 사용합니다.
    PERSONA_DRAFT_NOT_FOUND(HttpStatus.NOT_FOUND, "이어 쓸 수 있는 초안을 찾을 수 없습니다."),
    PERSONA_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "만들 수 있는 페르소나 수를 모두 사용했습니다."),
    JOB_NOT_FOUND(HttpStatus.NOT_FOUND, "분석 작업을 찾을 수 없습니다."),
    ANALYSIS_NOT_COMPLETED(HttpStatus.CONFLICT, "분석이 아직 완료되지 않았습니다."),
    PREVIEW_GENERATION_FAILED(HttpStatus.SERVICE_UNAVAILABLE, "예시 채팅을 만들지 못했습니다. 잠시 후 다시 시도해 주세요."),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "유효한 Access Token이 필요합니다.");

    private final HttpStatus httpStatus;
    private final String message;
}
