package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AnniversaryDaysTest {

    @Test
    @DisplayName("보통 날은 오늘 일 하나만 찾는다")
    void ordinaryDay() {
        assertThat(AnniversaryDays.of(LocalDate.of(2026, 3, 15))).containsExactly(15);
    }

    @Test
    @DisplayName("윤년이 아닌 해의 2월 28일에는 29일 기념일도 찾는다")
    void february28OfCommonYear() {
        assertThat(AnniversaryDays.of(LocalDate.of(2027, 2, 28))).containsExactly(28, 29);
    }

    @Test
    @DisplayName("윤년의 2월 28일에는 28일만 찾는다. 29일은 그다음 날 따로 찾는다")
    void february28OfLeapYear() {
        assertThat(AnniversaryDays.of(LocalDate.of(2028, 2, 28))).containsExactly(28);
        assertThat(AnniversaryDays.of(LocalDate.of(2028, 2, 29))).containsExactly(29);
    }
}
