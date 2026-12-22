package web.mvc.maju_back.subscription.toss.exception;

//처리됐는지 알 수 없다(시간 초과, 연결 실패, 5xx, 처리 중). 실패로 저장하지 말고 조회해서 확정한다.
public class TossResultUnknownException extends RuntimeException {

    public TossResultUnknownException(String reason) {
        super("토스 처리 결과를 알 수 없음: " + reason);
    }
}
