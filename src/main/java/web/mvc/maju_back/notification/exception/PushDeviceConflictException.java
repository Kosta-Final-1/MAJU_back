package web.mvc.maju_back.notification.exception;

/** 같은 토큰이 거의 동시에 두 번 등록돼 DB 고유 제약에 걸렸을 때 던진다. */
public class PushDeviceConflictException extends RuntimeException {
}
