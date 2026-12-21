package web.mvc.maju_back.notification.exception;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 알림 API의 오류 코드·HTTP 상태·메시지를 한곳에 모아 핸들러에서 문자열을 직접 쓰지 않게 한다. */
@Getter
@RequiredArgsConstructor
public enum NotificationErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 내용을 확인해 주세요."),
    // 같은 토큰이 거의 동시에 두 번 등록돼 고유 제약에 걸린 경우다.
    PUSH_DEVICE_CONFLICT(HttpStatus.CONFLICT, "기기 등록이 겹쳤습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus httpStatus;
    private final String message;
}
