package web.mvc.maju_back.auth.service;

import java.time.Duration;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.common.mail.MailDeliveryException;
import web.mvc.maju_back.common.mail.MailService;
import web.mvc.maju_back.email.dto.EmailVerificationResponse;
import web.mvc.maju_back.email.exception.EmailVerificationException;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;
import web.mvc.maju_back.email.support.VerificationCodeGenerator;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;

import static web.mvc.maju_back.email.exception.EmailVerificationException.Reason.*;
import static web.mvc.maju_back.email.policy.EmailVerificationPolicy.*;
import static web.mvc.maju_back.member.domain.MemberStatus.ACTIVE;

@Service
public class PasswordResetService {
    private final EmailVerificationRepository codes;
    private final MemberRepository members;
    private final VerificationCodeGenerator generator;
    private final MailService mail;
    private final PasswordEncoder encoder;
    private final LoginSessionService sessions;

    @Autowired
    public PasswordResetService(StringRedisTemplate redis, MemberRepository members,
            VerificationCodeGenerator generator, MailService mail, PasswordEncoder encoder, LoginSessionService sessions) {
        this(EmailVerificationRepository.passwordReset(redis), members, generator, mail, encoder, sessions);
    }

    PasswordResetService(EmailVerificationRepository codes, MemberRepository members,
            VerificationCodeGenerator generator, MailService mail, PasswordEncoder encoder, LoginSessionService sessions) {
        this.codes = codes;
        this.members = members;
        this.generator = generator;
        this.mail = mail;
        this.encoder = encoder;
        this.sessions = sessions;
    }

    public EmailVerificationResponse issue(String email, String ip) {
        UUID id = UUID.randomUUID();
        String code = generator.generateCode();
        try {
            checkLimit(codes.countIpRequest(ip));
            Member member = members.findByEmailAndStatusAndDeletedAtIsNull(email, ACTIVE).orElse(null);
            // 미가입 주소에도 동일한 요청 제한과 응답을 적용한다.
            checkLimit(codes.tryIssue(email, ip, id, digest(member, id, code)));
            if (member != null) {
                try {
                    mail.sendNotice(email, "비밀번호 재설정 인증번호",
                            "인증번호를 %d분 안에 입력해 주세요.".formatted(CODE_TTL.toMinutes()),
                            code, "직접 요청하지 않았다면 이 메일을 무시해 주세요.");
                } catch (MailDeliveryException failure) {
                    codes.cancelIssue(email, id);
                    throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
                }
            }
            return new EmailVerificationResponse(id, CODE_TTL.toSeconds(), COOLDOWN.toSeconds());
        } catch (DataAccessException failure) {
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
    }

    @Transactional
    public void reset(String email, UUID id, String code, String newPassword) {
        var member = members.findForUpdateByEmailAndStatusAndDeletedAtIsNull(email, ACTIVE).orElse(null);
        try {
            switch (codes.consumeResetCode(email, id, digest(member, id, code))) {
                case INVALID -> throw new EmailVerificationException(INVALID_VERIFICATION_CODE);
                case EXPIRED -> throw new EmailVerificationException(VERIFICATION_EXPIRED);
                case VERIFIED -> {
                    if (member == null) {
                        throw new EmailVerificationException(INVALID_VERIFICATION_CODE);
                    }
                }
            }
        } catch (DataAccessException failure) {
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
        member.updatePasswordHash(encoder.encode(newPassword));
        members.flush();
        sessions.revokeAllForLockedMember(member.getId());
    }

    // 재가입 또는 비밀번호 변경 전에 발급된 코드로는 재설정할 수 없다.
    private String digest(Member member, UUID id, String code) {
        String binding = member == null ? "missing" : member.getId() + ":" + member.getPasswordHash();
        return generator.hmac("password-reset:" + binding, id, code);
    }

    private void checkLimit(Duration wait) {
        if (wait.isPositive()) {
            throw new EmailVerificationException(VERIFICATION_RATE_LIMITED, wait);
        }
    }
}
