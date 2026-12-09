package web.mvc.maju_back.persona.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PersonaErrorCode {

    EXAMPLE(HttpStatus.BAD_REQUEST, "Example", "예시입니다.");

    private final HttpStatus httpStatus;
    private final String title;
    private final String message;
}
