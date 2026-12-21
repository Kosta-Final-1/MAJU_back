package web.mvc.maju_back.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 브라우저가 FCM에서 받은 토큰을 푸시 알림 대상으로 등록할 때 보내는 요청이다. */
public record PushDeviceRegisterRequest(
        @NotBlank
        @Size(max = TOKEN_MAX_LENGTH)
        String token
) {

    // FCM 토큰 길이는 정해져 있지 않아 넉넉히 잡고, 아주 긴 값이 DB에 들어오는 것만 막는다.
    static final int TOKEN_MAX_LENGTH = 4096;
}
