package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HolidayMessagesTest {

    private final HolidayMessages messages = new HolidayMessages();

    @Test
    @DisplayName("모든 공휴일은 말투마다 시간대별 문구가 비어 있지 않고 서로 다르다")
    void everyHolidayHasThreeDifferentTexts() {
        for (Holiday holiday : Holiday.values()) {
            for (SpeechTone tone : SpeechTone.values()) {
                String[] texts = Arrays.stream(NotificationSlot.values())
                        .map(slot -> messages.content(holiday, slot, tone))
                        .toArray(String[]::new);
                assertThat(texts).as("%s %s", holiday, tone)
                        .allSatisfy(text -> assertThat(text).isNotBlank())
                        .doesNotHaveDuplicates();
            }
        }
    }

    @Test
    @DisplayName("같은 공휴일·시간대에서 반말과 존댓말 문구가 다르다")
    void casualAndPoliteDiffer() {
        for (Holiday holiday : Holiday.values()) {
            for (NotificationSlot slot : NotificationSlot.values()) {
                assertThat(messages.content(holiday, slot, SpeechTone.CASUAL)).as("%s %s", holiday, slot)
                        .isNotEqualTo(messages.content(holiday, slot, SpeechTone.POLITE));
            }
        }
    }

    @Test
    @DisplayName("크리스마스 아침은 말투에 맞는 인사를 보낸다")
    void christmasMorning() {
        assertThat(messages.content(Holiday.CHRISTMAS, NotificationSlot.MORNING, SpeechTone.CASUAL))
                .isEqualTo("메리 크리스마스! 🎅");
        assertThat(messages.content(Holiday.CHRISTMAS, NotificationSlot.MORNING, SpeechTone.POLITE))
                .isEqualTo("메리 크리스마스예요! 🎅");
    }
}
