package web.mvc.maju_back.subscription.toss.exception;

import lombok.Getter;

//토스가 요청을 거절했다(4xx). 결제는 처리되지 않았다.
@Getter
public class TossDeclinedException extends RuntimeException {

    private final String code;

    public TossDeclinedException(String code) {
        super("토스 요청 거절: " + code);
        this.code = code;
    }
}
