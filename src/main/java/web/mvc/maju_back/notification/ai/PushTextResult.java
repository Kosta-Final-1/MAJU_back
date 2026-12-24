package web.mvc.maju_back.notification.ai;

/** AI가 돌려주는 알림 문구다. 응답 형식을 정해 두려고 필드 하나짜리 record로 받는다. */
public record PushTextResult(String message) {
}
