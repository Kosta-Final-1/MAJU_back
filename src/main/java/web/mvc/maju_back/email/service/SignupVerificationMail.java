package web.mvc.maju_back.email.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import web.mvc.maju_back.common.mail.MailService;
import web.mvc.maju_back.email.policy.EmailVerificationPolicy;

@Service
@RequiredArgsConstructor
public class SignupVerificationMail {

    private final MailService mailService;

    public void send(String email, String code) {
        if (code == null || !code.matches("[0-9]{6}")) {
            throw new IllegalArgumentException("인증번호는 숫자 6자리여야 합니다.");
        }
        mailService.sendNotice(email, "회원가입 이메일 인증번호",
                "아래 인증번호를 발급 후 %d분 안에 가입 화면에 입력해 주세요."
                        .formatted(EmailVerificationPolicy.CODE_TTL.toMinutes()),
                code, "직접 요청하지 않았다면 이 메일을 무시해 주세요.");
    }
}
