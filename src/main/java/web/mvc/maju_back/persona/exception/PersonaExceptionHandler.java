package web.mvc.maju_back.persona.exception;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice //컨트롤러로 들어오는 모든 에러를 여기서 받아서 처리한다
public class PersonaExceptionHandler {

    @ExceptionHandler
    //ProblemDetail: Http api에서 발생한 오류 정보를 표준화된 형태로 표현하는 객체
    public ProblemDetail example(){
        return null;
    }
}