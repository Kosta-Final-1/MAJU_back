package web.mvc.maju_back.email.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import web.mvc.maju_back.common.mail.MailDeliveryException;
import web.mvc.maju_back.email.exception.EmailVerificationException;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;
import web.mvc.maju_back.member.domain.MemberInputRules;

import static web.mvc.maju_back.email.exception.EmailVerificationException.Reason.*;
import static web.mvc.maju_back.email.policy.EmailVerificationPolicy.TOKEN_TTL;

@Service
@Slf4j
public class EmailVerificationService {

    public record Issued(long expiresInSeconds, long resendAfterSeconds) {}

    public record Verified(String verificationToken, long expiresInSeconds) {
        @Override
        public String toString() {
            return "Verified[token withheld]";
        }
    }

    private final SecureRandom random = new SecureRandom();
    private final EmailVerificationRepository repository;
    private final SignupVerificationMail mail;
    private final SecretKeySpec hmacKey;

    public EmailVerificationService(EmailVerificationRepository repository, SignupVerificationMail mail,
            @Value("${app.email.verification.hmac-key:${APP_EMAIL_VERIFICATION_HMAC_KEY:}}") String encodedKey) {
        this.repository = repository;
        this.mail = mail;
        this.hmacKey = decodeKey(encodedKey);
    }

    // 키 미설정 시 다른 기능은 기동하되 인증번호 발급·검증만 차단한다.
    private static SecretKeySpec decodeKey(String encodedKey) {
        if (encodedKey == null || encodedKey.isBlank()) {
            return null;
        }
        try {
            byte[] key = Base64.getDecoder().decode(encodedKey);
            if (key.length == 32) {
                return new SecretKeySpec(key, "HmacSHA256");
            }
            log.warn("Email verification key has invalid length");
        } catch (IllegalArgumentException failure) {
            log.warn("Email verification key has invalid encoding");
        }
        return null;
    }

    /** 호출자는 이메일 형식과 가입 가능 여부를 먼저 확인한다. */
    public Issued issue(String email) {
        String address = normalized(email);
        UUID issueId = UUID.randomUUID();
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        String digest = hmac(address, issueId, code);
        try {
            if (!repository.tryIssue(address, issueId, digest)) {
                throw new EmailVerificationException(VERIFICATION_RATE_LIMITED, repository.retryAfter(address));
            }
            try {
                mail.send(address, code);
            } catch (MailDeliveryException failure) {
                repository.cancelIssue(address, issueId);
                throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
            }
            var remaining = repository.remaining(address, issueId)
                    .orElseThrow(() -> new EmailVerificationException(VERIFICATION_EXPIRED));
            return new Issued(remaining.codeSeconds(), remaining.cooldownSeconds());
        } catch (DataAccessException failure) {
            log.warn("Redis verification issue failed errorType={}", failure.getClass().getSimpleName());
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
    }

    public Verified confirm(String email, String code) {
        String address = normalized(email);
        if (code == null || !code.matches("[0-9]{6}")) {
            throw new EmailVerificationException(INVALID_VERIFICATION_CODE);
        }
        try {
            UUID issueId = repository.currentIssue(address)
                    .orElseThrow(() -> new EmailVerificationException(VERIFICATION_EXPIRED));
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            return switch (repository.confirm(address, issueId, hmac(address, issueId, code), token)) {
                case VERIFIED -> new Verified(token, TOKEN_TTL.toSeconds());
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

    private String hmac(String address, UUID issueId, String code) {
        if (hmacKey == null) {
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(hmacKey);
            String input = "signup:" + issueId + ":" + address + ":" + code;
            return HexFormat.of().formatHex(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException | IllegalArgumentException failure) {
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
    }
}
