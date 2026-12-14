package web.mvc.maju_back.memory.controller;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.memory.exception.*;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;

//전역 ImageExceptionHandler보다 먼저 처리해, memory 요청의 타입 변환 오류도 우리 에러 형식으로 응답한다
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = MemoryController.class)
public class MemoryExceptionHandler {
    //MethodArgumentNotValidException : 메서드 인자가 유효하지 않을때 -> @Valid 실패
    //HttpMessageNotReadableException : Json이 깨졌을때
    //MethodArgumentTypeMismatchException : 메서드 인자/타입이 안맞을때
    //스프링이 내는 에러를 커스텀 하는 메서드
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return toErrorResponse(MemoryErrorCode.INVALID_REQUEST);
    }

    //=======================Memory=========================//
    //InvalidYearException이 던져지면 아래 메서드를 실행한다
    @ExceptionHandler(InvalidYearException.class)
    public ResponseEntity<ApiError> handleInvalidYear() {
        return toErrorResponse(MemoryErrorCode.INVALID_YEAR); 
    }

    @ExceptionHandler(InvalidMonthException.class)
    public ResponseEntity<ApiError> handleInvalidMonth() {
        return toErrorResponse(MemoryErrorCode.INVALID_MONTH);
    }

    @ExceptionHandler(InvalidDateException.class)
    public ResponseEntity<ApiError> handleInvalidDate() {
        return toErrorResponse(MemoryErrorCode.INVALID_DATE);
    }

    @ExceptionHandler(MemoryNotFoundException.class)
    public ResponseEntity<ApiError> handleMemoryNotFound() {
        return toErrorResponse(MemoryErrorCode.MEMORY_NOT_FOUND);
    }

    //================페르소나====================//
    @ExceptionHandler(PersonaNotFoundException.class)
    public ResponseEntity<ApiError> handlePersonaNotFound() {
        return toErrorResponse(MemoryErrorCode.PERSONA_NOT_FOUND);
    }

    //=============헬퍼 메서드===============//
    //응답 객체로 만드는 메서드
    private ResponseEntity<ApiError> toErrorResponse(MemoryErrorCode errorCode) {

        HttpStatus status = errorCode.getHttpStatus();
        String code = errorCode.name();
        String message = errorCode.getMessage();

        //응답 본문 만들기
        ApiError body = ApiError.of(code, message);

        //상태코드 + 응답 본문 합쳐서 반환
        return ResponseEntity.status(status).body(body);
    }
}
