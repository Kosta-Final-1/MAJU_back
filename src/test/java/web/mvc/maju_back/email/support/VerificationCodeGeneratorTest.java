package web.mvc.maju_back.email.support;

import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VerificationCodeGeneratorTest {
    private final VerificationCodeGenerator generator =
            new VerificationCodeGenerator(Base64.getEncoder().encodeToString(new byte[32]));

    @Test
    void generatesSixDigitsAndUrlSafeToken() {
        assertThat(generator.generateCode()).matches("[0-9]{6}");
        String token = generator.generateToken();
        assertThat(token).matches("[A-Za-z0-9_-]{43}");
        assertThat(Base64.getUrlDecoder().decode(token)).hasSize(32);
    }

    @Test
    void preservesExistingSignupHmacFormatAndLeadingZeros() {
        UUID issueId = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
        assertThat(generator.hmac("user@example.com", issueId, "012345"))
                .isEqualTo("ef91a2a2ad00a9f19414f1b6dd4865df14f41543d8d25b55ac3ee69f9dc5e857");
    }
}
