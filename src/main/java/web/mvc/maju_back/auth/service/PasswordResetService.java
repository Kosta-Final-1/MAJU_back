package web.mvc.maju_back.auth.service;

import java.time.Duration;
import java.util.UUID;
import java.util.function.LongSupplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.auth.session.AuthMemberLock;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.common.mail.MailDeliveryException;
import web.mvc.maju_back.common.mail.MailService;
import web.mvc.maju_back.email.dto.EmailVerificationResponse;
import web.mvc.maju_back.email.exception.EmailVerificationException;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;
import web.mvc.maju_back.email.support.VerificationCodeGenerator;
import web.mvc.maju_back.email.repository.EmailVerificationRepository.Confirmation;
import web.mvc.maju_back.member.repository.MemberRepository;

import static web.mvc.maju_back.email.exception.EmailVerificationException.Reason.*;
import static web.mvc.maju_back.email.policy.EmailVerificationPolicy.*;
import static web.mvc.maju_back.member.domain.MemberStatus.ACTIVE;

@Slf4j
@Service
public class PasswordResetService {
    private final EmailVerificationRepository codes;
    private final MemberRepository members;
    private final VerificationCodeGenerator generator;
    private final MailService mail;
    private final PasswordEncoder encoder;
    private final LoginSessionService sessions;

    private final AuthMemberLock memberLock;
    private final LongSupplier nanoTime;

    @Autowired
    public PasswordResetService(StringRedisTemplate redis, MemberRepository members,
            VerificationCodeGenerator generator, MailService mail, PasswordEncoder encoder, LoginSessionService sessions,
            AuthMemberLock memberLock) {
        this(EmailVerificationRepository.passwordReset(redis), members, generator, mail, encoder, sessions, memberLock, System::nanoTime);
    }

    PasswordResetService(EmailVerificationRepository codes, MemberRepository members,
            VerificationCodeGenerator generator, MailService mail, PasswordEncoder encoder, LoginSessionService sessions,
            AuthMemberLock memberLock, LongSupplier nanoTime) {
        this.codes = codes;
        this.members = members;
        this.generator = generator;
        this.mail = mail;
        this.encoder = encoder;
        this.sessions = sessions;
        this.memberLock = memberLock;
        this.nanoTime = nanoTime;
    }

    public EmailVerificationResponse issue(String email, String ip) {
        UUID id = UUID.randomUUID();
        String code = generator.generateCode();
        try {
            checkLimit(codes.countIpRequest(ip));
            var member = members.findCredentialsByEmailAndStatusAndDeletedAtIsNull(email, ACTIVE).orElse(null);
            // 미가입 주소에도 동일한 요청 제한과 응답을 적용한다.
            String digest = digest(member, id, code);
            long started = nanoTime.getAsLong();
            checkLimit(codes.tryIssue(email, ip, id, digest));
            if (member != null) {
                try {
                    mail.sendNotice(email, "비밀번호 재설정 인증번호",
                            "인증번호를 %d분 안에 입력해 주세요.".formatted(CODE_TTL.toMinutes()),
                            code, "직접 요청하지 않았다면 이 메일을 무시해 주세요.");
                } catch (MailDeliveryException failure) {
                    log.warn("Password reset mail delivery failed");
                    codes.discardResetCode(email, id);
                }
            }
            long elapsed = Duration.ofNanos(nanoTime.getAsLong() - started).toSeconds();
            long remaining = CODE_TTL.toSeconds() - elapsed;
            if (remaining <= 0) {
                throw new EmailVerificationException(VERIFICATION_EXPIRED);
            }
            return new EmailVerificationResponse(id, remaining, Math.max(0, COOLDOWN.toSeconds() - elapsed));
        } catch (DataAccessException failure) {
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
    }

    @Transactional
    public void reset(String email, UUID id, String code, String newPassword) {
        var snapshot = members.findCredentialsByEmailAndStatusAndDeletedAtIsNull(email, ACTIVE).orElse(null);
        String candidate = digest(snapshot, id, code);
        try {
            requireVerified(codes.checkResetCode(email, id, candidate));
        } catch (DataAccessException failure) {
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
        if (snapshot == null) {
            throw new EmailVerificationException(INVALID_VERIFICATION_CODE);
        }

        // 대기 중 탈퇴, 재가입, 비밀번호 변경 또는 다른 요청의 코드 소비를 다시 확인한다.
        var member = memberLock.activeMember(snapshot.getId())
                .orElseThrow(() -> new EmailVerificationException(INVALID_VERIFICATION_CODE));
        if (!email.equals(member.getEmail()) || !member.getPasswordHash().equals(snapshot.getPasswordHash())) {
            throw new EmailVerificationException(INVALID_VERIFICATION_CODE);
        }
        try {
            requireVerified(codes.consumeResetCode(email, id, candidate));
        } catch (DataAccessException failure) {
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
        member.updatePasswordHash(encoder.encode(newPassword));
        members.flush();
        sessions.revokeAllForLockedMember(member.getId());
    }

    private void requireVerified(Confirmation result) {
        switch (result) {
            case INVALID -> throw new EmailVerificationException(INVALID_VERIFICATION_CODE);
            case EXPIRED -> throw new EmailVerificationException(VERIFICATION_EXPIRED);
            case VERIFIED -> { }
        }
    }

    // 재가입 또는 비밀번호 변경 전에 발급된 코드로는 재설정할 수 없다.
    private String digest(MemberRepository.ResetCredentials member, UUID id, String code) {
        String binding = member == null ? "missing" : member.getId() + ":" + member.getPasswordHash();
        return generator.hmac("password-reset:" + binding, id, code);
    }

    private void checkLimit(Duration wait) {
        if (wait.isPositive()) {
            throw new EmailVerificationException(VERIFICATION_RATE_LIMITED, wait);
        }
    }
}
