package web.mvc.maju_back.common.mail;

public class MailDeliveryException extends RuntimeException {
    public MailDeliveryException() {
        super("메일을 발송할 수 없습니다.");
    }
}
