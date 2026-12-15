package web.mvc.maju_back.persona.analysis.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum KaKaoAnalysisErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 내용을 확인해 주세요."),
    PERSONA_NOT_FOUND(HttpStatus.NOT_FOUND, "페르소나를 찾을 수 없습니다."),
    FILE_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "대화 파일은 최대 5MB까지 업로드할 수 있습니다."),
    INVALID_FILE_ENCODING(HttpStatus.UNPROCESSABLE_CONTENT, "UTF-8 텍스트 파일만 업로드할 수 있습니다."),
    NO_MESSAGES(HttpStatus.UNPROCESSABLE_CONTENT, "대화 메시지를 찾을 수 없습니다. 카카오톡에서 내보낸 파일인지 확인해 주세요.");

    private final HttpStatus httpStatus;
    private final String message;
}
