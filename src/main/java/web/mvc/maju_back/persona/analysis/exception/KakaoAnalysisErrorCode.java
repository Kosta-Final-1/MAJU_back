package web.mvc.maju_back.persona.analysis.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum KakaoAnalysisErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 내용을 확인해 주세요."),
    PERSONA_NOT_FOUND(HttpStatus.NOT_FOUND, "페르소나를 찾을 수 없습니다."),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "대화 파일은 최대 5MB까지 업로드할 수 있습니다."),
    INVALID_FILE_ENCODING(HttpStatus.UNPROCESSABLE_CONTENT, "UTF-8 텍스트 파일만 업로드할 수 있습니다."),
    NO_MESSAGES(HttpStatus.UNPROCESSABLE_CONTENT, "대화 메시지를 찾을 수 없습니다. 카카오톡에서 내보낸 파일인지 확인해 주세요."),

    CONSENT_REQUIRED(HttpStatus.BAD_REQUEST, "타인 정보 이용에 동의해야 분석할 수 있습니다."),
    ANALYSIS_IN_PROGRESS(HttpStatus.CONFLICT, "이미 진행 중인 분석이 있습니다."),
    SPEAKER_NOT_FOUND(HttpStatus.UNPROCESSABLE_CONTENT, "선택한 화자의 대화를 찾을 수 없습니다."),
    NOT_ENOUGH_MESSAGE(HttpStatus.UNPROCESSABLE_CONTENT, "분석하기에 메시지가 너무 적습니다."),
    ANALYSIS_BUSY(HttpStatus.SERVICE_UNAVAILABLE, "분석 요청이 많습니다. 잠시 후 다시 시도해 주세요."),
    JOB_NOT_FOUND(HttpStatus.NOT_FOUND, "분석 작업을 찾을 수 없습니다."),

    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다.");

    private final HttpStatus httpStatus;
    private final String message;
}
