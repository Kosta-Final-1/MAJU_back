package web.mvc.maju_back.email.support;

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
import org.springframework.stereotype.Component;
import web.mvc.maju_back.email.exception.EmailVerificationException;

import static web.mvc.maju_back.email.exception.EmailVerificationException.Reason.VERIFICATION_UNAVAILABLE;

@Component
@Slf4j
public class VerificationCodeGenerator {
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec hmacKey;

    public VerificationCodeGenerator(
            @Value("${app.email.verification.hmac-key:${APP_EMAIL_VERIFICATION_HMAC_KEY:}}") String encodedKey) {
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

    public String generateCode() {
        return String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
    }

    public String generateToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hmac(String address, UUID issueId, String code) {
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
