package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AnniversaryPersonaTest {

    @Test
    @DisplayName("관계 칩에 가족이 있으면 가족 대상이다")
    void familyChip() {
        assertThat(persona("가족").matches(HolidayAudience.FAMILY)).isTrue();
    }

    @Test
    @DisplayName("여러 칩 중 하나만 맞아도 되고, 쉼표 뒤 공백은 무시한다")
    void oneOfManyChipsWithSpaces() {
        assertThat(persona("친구, 가족").matches(HolidayAudience.FAMILY)).isTrue();
        assertThat(persona("가족,회사 동료").matches(HolidayAudience.COWORKER)).isTrue();
    }

    @Test
    @DisplayName("칩 이름이 들어만 있고 같지 않으면 대상이 아니다")
    void partialWordDoesNotMatch() {
        assertThat(persona("가족같은 친구").matches(HolidayAudience.FAMILY)).isFalse();
        assertThat(persona("반려동물").matches(HolidayAudience.FAMILY)).isFalse();
    }

    @Test
    @DisplayName("관계가 비어 있으면 가족·회사 동료 대상이 아니다")
    void emptyRelationship() {
        assertThat(persona(null).matches(HolidayAudience.FAMILY)).isFalse();
        assertThat(persona("").matches(HolidayAudience.COWORKER)).isFalse();
        assertThat(persona("  ").matches(HolidayAudience.FAMILY)).isFalse();
    }

    @Test
    @DisplayName("모두 대상이면 관계와 상관없이 보낸다")
    void allAudience() {
        assertThat(persona("반려동물").matches(HolidayAudience.ALL)).isTrue();
        assertThat(persona(null).matches(HolidayAudience.ALL)).isTrue();
    }

    @Test
    @DisplayName("말투 칩에 반말이 있으면 반말이다")
    void casualChip() {
        assertThat(speech("반말").tone()).isEqualTo(SpeechTone.CASUAL);
        assertThat(speech("짧고 담백하게, 반말").tone()).isEqualTo(SpeechTone.CASUAL);
        assertThat(speech("반말\n밥은 먹었어?를 자주 말해요").tone()).isEqualTo(SpeechTone.CASUAL);
    }

    @Test
    @DisplayName("반말 칩이 없으면 존댓말이다")
    void politeWithoutCasualChip() {
        assertThat(speech("짧고 담백하게").tone()).isEqualTo(SpeechTone.POLITE);
        assertThat(speech("반말투").tone()).isEqualTo(SpeechTone.POLITE);
    }

    @Test
    @DisplayName("메모에만 반말이라는 글자가 있으면 칩이 아니라서 존댓말이다")
    void casualOnlyInMemo() {
        assertThat(speech("짧고 담백하게\n반말은 안 써요").tone()).isEqualTo(SpeechTone.POLITE);
        assertThat(speech("\n반말로 해줘").tone()).isEqualTo(SpeechTone.POLITE);
    }

    @Test
    @DisplayName("말투가 비어 있으면 존댓말이다")
    void politeWhenEmpty() {
        assertThat(speech(null).tone()).isEqualTo(SpeechTone.POLITE);
        assertThat(speech("").tone()).isEqualTo(SpeechTone.POLITE);
        assertThat(speech("  ").tone()).isEqualTo(SpeechTone.POLITE);
    }

    private AnniversaryPersona persona(String relationship) {
        return new AnniversaryPersona(1L, "젠남", relationship, null);
    }

    private AnniversaryPersona speech(String speechStyle) {
        return new AnniversaryPersona(1L, "젠남", "가족", speechStyle);
    }
}
