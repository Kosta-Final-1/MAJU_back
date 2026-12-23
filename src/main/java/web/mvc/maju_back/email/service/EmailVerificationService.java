package web.mvc.maju_back.email.service;

import java.time.Duration;
import java.util.UUID;
import java.util.function.LongSupplier;

import org.springframework.beans.factory.annotation.Autowired;
import lombok.extern.slf4j.Slf4j;

import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import web.mvc.maju_back.common.mail.MailDeliveryException;
import web.mvc.maju_back.email.dto.EmailVerificationResponse;
import web.mvc.maju_back.email.dto.EmailVerificationConfirmResponse;
import web.mvc.maju_back.email.exception.EmailVerificationException;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;
import web.mvc.maju_back.email.support.VerificationCodeGenerator;
import web.mvc.maju_back.member.domain.MemberInputRules;

import static web.mvc.maju_back.email.exception.EmailVerificationException.Reason.*;
import static web.mvc.maju_back.email.policy.EmailVerificationPolicy.*;

@Service
@Slf4j
public class EmailVerificationService {

    private final EmailVerificationRepository repository;
    private final SignupVerificationMail mail;
    private final VerificationCodeGenerator generator;
    private final LongSupplier nanoTime;

    @Autowired
    public EmailVerificationService(EmailVerificationRepository repository, SignupVerificationMail mail,
                                    VerificationCodeGenerator generator) {
        this(repository, mail, generator, System::nanoTime);
    }

    EmailVerificationService(EmailVerificationRepository repository, SignupVerificationMail mail,
                             VerificationCodeGenerator generator, LongSupplier nanoTime) {
        this.repository = repository;
        this.mail = mail;
        this.generator = generator;
        this.nanoTime = nanoTime;
    }

    /** 호출자는 이메일 형식과 가입 가능 여부를 먼저 확인한다. */
    public EmailVerificationResponse issue(String email, String ip) {
        String address = normalized(email);
        UUID issueId = UUID.randomUUID();
        String code = generator.generateCode();
        String digest = generator.hmac(address, issueId, code);
        try {
            // 화면 타이머는 단조 시계로 추정한다. 실제 만료와 재발송 허용 여부는 Redis가 결정한다.
            long started = nanoTime.getAsLong();
            var wait = repository.tryIssue(address, ip, issueId, digest);
            if (wait.isPositive()) {
                throw new EmailVerificationException(VERIFICATION_RATE_LIMITED, wait);
            }
            try {
                mail.send(address, code);
            } catch (MailDeliveryException failure) {
                repository.cancelIssue(address, issueId);
                throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
            }
            long elapsedSeconds = Duration.ofNanos(nanoTime.getAsLong() - started).toSeconds();
            long expiresIn = CODE_TTL.toSeconds() - elapsedSeconds;
            if (expiresIn <= 0) {
                throw new EmailVerificationException(VERIFICATION_EXPIRED);
            }
            return new EmailVerificationResponse(issueId, expiresIn,
                    Math.max(0, COOLDOWN.toSeconds() - elapsedSeconds));
        } catch (DataAccessException failure) {
            log.warn("Redis verification issue failed errorType={}", failure.getClass().getSimpleName());
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
    }

    public EmailVerificationConfirmResponse confirm(String email, UUID issueId, String code) {
        String address = normalized(email);
        if (code == null || !code.matches("[0-9]{6}")) {
            throw new EmailVerificationException(INVALID_VERIFICATION_CODE);
        }
        try {
            String token = generator.generateToken();
            return switch (repository.confirm(address, issueId, generator.hmac(address, issueId, code), token)) {
                case VERIFIED -> new EmailVerificationConfirmResponse(token, TOKEN_TTL.toSeconds());
                case INVALID -> throw new EmailVerificationException(INVALID_VERIFICATION_CODE);
                case EXPIRED -> throw new EmailVerificationException(VERIFICATION_EXPIRED);
            };
        } catch (DataAccessException failure) {
            log.warn("Redis verification confirm failed errorType={}", failure.getClass().getSimpleName());
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
    }

    public void consume(String email, String token) {
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) {
            throw new EmailVerificationException(INVALID_VERIFICATION_TOKEN);
        }
        try {
            switch (repository.consume(normalized(email), token)) {
                case CONSUMED -> { }
                case MISMATCH -> throw new EmailVerificationException(INVALID_VERIFICATION_TOKEN);
                case MISSING -> throw new EmailVerificationException(VERIFICATION_TOKEN_EXPIRED);
            }
        } catch (DataAccessException failure) {
            log.warn("Redis verification consume failed errorType={}", failure.getClass().getSimpleName());
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
    }

    private String normalized(String email) {
        Assert.hasText(email, "이메일이 필요합니다.");
        return MemberInputRules.normalizeEmail(email);
    }
}
