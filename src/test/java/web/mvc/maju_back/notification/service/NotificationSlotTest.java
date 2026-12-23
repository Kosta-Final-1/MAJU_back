package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class NotificationSlotTest {

    @ParameterizedTest(name = "{0}시 → {1}")
    @CsvSource({
            "9, MORNING", "13, MORNING",
            "14, AFTERNOON", "19, AFTERNOON",
            "20, EVENING", "21, EVENING"
    })
    @DisplayName("오후 14시, 저녁 20시 시작이면 시각으로 시간대를 고른다")
    void slotByHour(int hour, NotificationSlot expected) {
        assertThat(NotificationSlot.at(hour, 14, 20)).isEqualTo(expected);
    }
}
