package web.mvc.maju_back.member.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import web.mvc.maju_back.member.image.InvalidProfileImageException;

@RestControllerAdvice(assignableTypes = MemberController.class)
public class MemberExceptionHandler {

    @ExceptionHandler({
            MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            MissingServletRequestPartException.class
    })
    public ResponseEntity<ErrorResponse> handleInvalidRequest() {
        return ResponseEntity.badRequest().body(new ErrorResponse("INVALID_REQUEST"));
    }

    @ExceptionHandler(InvalidProfileImageException.class)
    public ResponseEntity<ErrorResponse> handleInvalidProfileImage() {
        return ResponseEntity.badRequest().body(new ErrorResponse("INVALID_PROFILE_IMAGE"));
    }

    public record ErrorResponse(String code) {
    }
}
