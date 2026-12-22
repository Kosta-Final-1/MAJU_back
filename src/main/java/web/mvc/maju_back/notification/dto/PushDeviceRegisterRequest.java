package web.mvc.maju_back.notification.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 브라우저가 FCM에서 받은 토큰을 푸시 알림 대상으로 등록할 때 보내는 요청이다. */
public record PushDeviceRegisterRequest(
        @NotBlank
        @Size(max = TOKEN_MAX_LENGTH)
        String token
) {

    // FCM 토큰은 보통 150~200자다. 토큰 칸의 UNIQUE 인덱스는 한 값이 약 2.7KB를 넘으면 저장이 실패해(500),
    // 그보다 한참 작게 잡아 너무 긴 값은 저장 전에 400으로 막는다.
    static final int TOKEN_MAX_LENGTH = 512;
}
