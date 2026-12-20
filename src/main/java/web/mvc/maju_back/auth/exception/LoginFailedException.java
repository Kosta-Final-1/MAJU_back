package web.mvc.maju_back.auth.exception;

/** 인증 이후 세션 또는 토큰 발급을 완료하지 못한 경우입니다. */
public class LoginFailedException extends RuntimeException {

    public LoginFailedException(RuntimeException cause) {
        super("Login could not be completed", cause);
    }
}
