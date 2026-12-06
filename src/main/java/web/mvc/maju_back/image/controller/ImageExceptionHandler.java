package web.mvc.maju_back.image.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.image.exception.ImageNotFoundException;
import web.mvc.maju_back.image.exception.InvalidImageException;

@RestControllerAdvice(assignableTypes = ImageController.class)
public class ImageExceptionHandler {

    @ExceptionHandler({MissingServletRequestPartException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> handleInvalidRequest() {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                .body(ApiError.of("INVALID_REQUEST", "요청 내용을 확인해 주세요."));
    }

    @ExceptionHandler(InvalidImageException.class)
    public ResponseEntity<ApiError> handleInvalidImage() {
        return ResponseEntity.badRequest().contentType(MediaType.APPLICATION_JSON)
                .body(ApiError.of("INVALID_IMAGE", "이미지 형식과 크기를 확인해 주세요."));
    }

    @ExceptionHandler(ImageNotFoundException.class)
    public ResponseEntity<ApiError> handleImageNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                .body(ApiError.of("IMAGE_NOT_FOUND", "이미지를 찾을 수 없습니다."));
    }
}
