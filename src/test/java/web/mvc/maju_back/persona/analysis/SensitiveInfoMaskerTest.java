package web.mvc.maju_back.persona.analysis;

import org.junit.jupiter.api.Test;
import web.mvc.maju_back.persona.analysis.parser.SensitiveInfoMasker;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class SensitiveInfoMaskerTest {

    @Test
    void masksEmails() {
        assertEquals("메일 [이메일] 이야, [이메일]",
                SensitiveInfoMasker.mask("메일 a.b+c@ex-am.co.kr 이야, x@y.com"));
    }

    @Test
    void handlesVeryLongWordQuickly() {
        String text = "A".repeat(100_000);

        // 수정 전 정규식은 이 길이에서 수십 초가 걸린다
        assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> assertEquals(text, SensitiveInfoMasker.mask(text)));
    }
}
