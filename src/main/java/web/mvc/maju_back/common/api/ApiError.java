package web.mvc.maju_back.common.api;

import java.time.Instant;

// 에러 처리를 공통으로 처리하는 곳 code, message, date 객체 타입으로 사용하면 됩니다.
public record ApiError(String code, String message, Instant date) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Instant.now());
    }

    public static ApiError unauthorized() {
        return of("UNAUTHORIZED", "유효한 Access Token이 필요합니다.");
    }
}
