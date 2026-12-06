package web.mvc.maju_back.common.api;

import java.time.Instant;

public record ApiError(String code, String message, Instant date) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Instant.now());
    }
}
