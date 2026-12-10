package web.mvc.maju_back.persona.exception;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice //컨트롤러로 들어오는 모든 에러를 여기서 받아서 처리한다
public class PersonaExceptionHandler {

//    @ExceptionHandler
//    public ProblemDetail example(){
//        return null;
//    }
}