package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HolidayTest {

    @Test
    @DisplayName("12월 25일은 크리스마스다")
    void christmas() {
        assertThat(Holiday.on(LocalDate.of(2026, 12, 25))).contains(Holiday.CHRISTMAS);
    }

    @Test
    @DisplayName("공휴일이 아닌 날은 빈 값이다")
    void ordinaryDay() {
        assertThat(Holiday.on(LocalDate.of(2026, 12, 24))).isEmpty();
    }

    @Test
    @DisplayName("연도와 상관없이 월·일로 찾고, 어버이날은 가족만 보낸다")
    void parentsDayInAnotherYear() {
        assertThat(Holiday.on(LocalDate.of(2030, 5, 8))).contains(Holiday.PARENTS_DAY);
        assertThat(Holiday.PARENTS_DAY.audience()).isEqualTo(HolidayAudience.FAMILY);
        assertThat(HolidayAudience.FAMILY.relationshipChip()).isEqualTo("가족");
    }

    @Test
    @DisplayName("스승의날은 회사 동료만 보낸다")
    void teachersDayAudience() {
        assertThat(Holiday.TEACHERS_DAY.audience()).isEqualTo(HolidayAudience.COWORKER);
        assertThat(HolidayAudience.COWORKER.relationshipChip()).isEqualTo("회사 동료");
        assertThat(HolidayAudience.ALL.relationshipChip()).isNull();
    }

    @Test
    @DisplayName("한 해의 첫날과 마지막 날을 각각 찾는다")
    void firstAndLastDayOfYear() {
        assertThat(Holiday.on(LocalDate.of(2027, 1, 1))).contains(Holiday.NEW_YEAR);
        assertThat(Holiday.on(LocalDate.of(2026, 12, 31))).contains(Holiday.NEW_YEARS_EVE);
    }

    @Test
    @DisplayName("같은 날짜의 공휴일이 두 개 있으면 안 된다")
    void noDuplicateDates() {
        long distinctDates = Arrays.stream(Holiday.values()).map(Holiday::monthDay).distinct().count();
        assertThat(distinctDates).isEqualTo(Holiday.values().length);
    }
}
