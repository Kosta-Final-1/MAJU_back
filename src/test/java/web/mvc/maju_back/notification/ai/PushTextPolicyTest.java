package web.mvc.maju_back.notification.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PushTextPolicyTest {

    @Test
    @DisplayName("정상 문구는 그대로 쓴다")
    void acceptNormalText() {
        assertThat(PushTextPolicy.accept("메리 크리스마스, 우리 딸!")).contains("메리 크리스마스, 우리 딸!");
    }

    @Test
    @DisplayName("앞뒤 공백은 지우고 쓴다")
    void stripSpaces() {
        assertThat(PushTextPolicy.accept("  밥은 먹었니?  ")).contains("밥은 먹었니?");
    }

    @Test
    @DisplayName("null, 빈 글자, 공백뿐인 글자는 버린다")
    void rejectBlank() {
        assertThat(PushTextPolicy.accept(null)).isEmpty();
        assertThat(PushTextPolicy.accept("")).isEmpty();
        assertThat(PushTextPolicy.accept("   ")).isEmpty();
    }

    @Test
    @DisplayName("줄이 바뀐 문구는 버린다")
    void rejectLineBreak() {
        assertThat(PushTextPolicy.accept("첫 줄\n둘째 줄")).isEmpty();
        assertThat(PushTextPolicy.accept("첫 줄\r\n둘째 줄")).isEmpty();
    }

    @Test
    @DisplayName("가운데 유니코드 줄바꿈(U+0085, U+2028, U+2029)이 있는 문구도 버린다")
    void rejectUnicodeLineBreak() {
        assertThat(PushTextPolicy.accept("안녕\u0085오늘도 잘 지내")).isEmpty();
        assertThat(PushTextPolicy.accept("안녕\u2028오늘도 잘 지내")).isEmpty();
        assertThat(PushTextPolicy.accept("안녕\u2029오늘도 잘 지내")).isEmpty();
    }

    @Test
    @DisplayName("최대 글자 수와 같으면 쓴다")
    void acceptMaxLength() {
        String text = "가".repeat(PushTextPolicy.MAX_LENGTH);

        assertThat(PushTextPolicy.accept(text)).contains(text);
    }

    @Test
    @DisplayName("최대 글자 수보다 한 글자 길면 버린다")
    void rejectOverMaxLength() {
        assertThat(PushTextPolicy.accept("가".repeat(PushTextPolicy.MAX_LENGTH + 1))).isEmpty();
    }

    @Test
    @DisplayName("이모지는 한 글자로 센다")
    void countEmojiAsOneLetter() {
        String text = "가".repeat(PushTextPolicy.MAX_LENGTH - 1) + "🎄";

        assertThat(text.length()).isGreaterThan(PushTextPolicy.MAX_LENGTH);
        assertThat(PushTextPolicy.accept(text)).contains(text);
    }
}
