package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class UndatedDaysTest {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    @Test
    @DisplayName("DB 후보는 어제·오늘·내일의 월·일이다")
    void candidatesAroundToday() {
        LocalDate today = LocalDate.of(2026, 3, 15);

        assertThat(UndatedDays.candidateMonths(today)).containsExactly(3);
        assertThat(UndatedDays.candidateDays(today)).containsExactly(14, 15, 16);
    }

    @Test
    @DisplayName("달이 바뀌는 날은 두 달이 후보가 된다")
    void candidatesAcrossMonths() {
        LocalDate today = LocalDate.of(2027, 3, 1);

        assertThat(UndatedDays.candidateMonths(today)).containsExactly(2, 3);
        assertThat(UndatedDays.candidateDays(today)).containsExactly(1, 2, 28, 29);
    }

    @Test
    @DisplayName("평년 3월 1일에도 윤년 한국 3월 1일 새벽(UTC 2월 29일)에 남긴 기억을 찾는다")
    void commonYearMarchFirstFindsLeapYearMemory() {
        LocalDate today = LocalDate.of(2025, 3, 1);
        Instant leapYearEarlyMorning = Instant.parse("2024-02-29T15:30:00Z");

        // DB가 UTC로 꺼내는 일은 29라 후보에 있어야 하고, 한국 날짜로는 3월 1일이라 오늘이 맞다.
        assertThat(UndatedDays.candidateDays(today)).contains(29);
        assertThat(UndatedDays.isToday(leapYearEarlyMorning, today, KOREA)).isTrue();
    }

    @Test
    @DisplayName("윤년 3월 1일에도 평년 한국 3월 1일 새벽(UTC 2월 28일)에 남긴 기억을 찾는다")
    void leapYearMarchFirstFindsCommonYearMemory() {
        LocalDate today = LocalDate.of(2028, 3, 1);
        Instant commonYearEarlyMorning = Instant.parse("2027-02-28T16:00:00Z");

        assertThat(UndatedDays.candidateDays(today)).contains(28);
        assertThat(UndatedDays.isToday(commonYearEarlyMorning, today, KOREA)).isTrue();
    }

    @Test
    @DisplayName("윤년이 아닌 해의 2월 28일에는 29일도 후보에 넣는다")
    void february28OfCommonYearIncludes29() {
        assertThat(UndatedDays.candidateDays(LocalDate.of(2027, 2, 28))).contains(28, 29);
    }

    @Test
    @DisplayName("한국 새벽(UTC로는 전날)에 남긴 기억도 한국 날짜로 오늘이 맞다")
    void usesKoreanDate() {
        Instant koreanEarlyMorning = Instant.parse("2025-03-14T15:30:00Z");

        assertThat(UndatedDays.isToday(koreanEarlyMorning, LocalDate.of(2026, 3, 15), KOREA)).isTrue();
        assertThat(UndatedDays.isToday(koreanEarlyMorning, LocalDate.of(2026, 3, 14), KOREA)).isFalse();
    }

    @Test
    @DisplayName("한국 밤 11시 59분에 남긴 기억은 다음 날이 아니다")
    void lastMinuteOfKoreanDay() {
        Instant koreanLateNight = Instant.parse("2025-03-15T14:59:00Z");

        assertThat(UndatedDays.isToday(koreanLateNight, LocalDate.of(2026, 3, 15), KOREA)).isTrue();
        assertThat(UndatedDays.isToday(koreanLateNight, LocalDate.of(2026, 3, 16), KOREA)).isFalse();
    }

    @Test
    @DisplayName("2월 29일에 남긴 기억은 윤년이 아닌 해에 2월 28일에 보낸다")
    void february29Memory() {
        Instant leapDay = Instant.parse("2028-02-29T03:00:00Z");

        assertThat(UndatedDays.isToday(leapDay, LocalDate.of(2029, 2, 28), KOREA)).isTrue();
        assertThat(UndatedDays.isToday(leapDay, LocalDate.of(2032, 2, 28), KOREA)).isFalse();
        assertThat(UndatedDays.isToday(leapDay, LocalDate.of(2032, 2, 29), KOREA)).isTrue();
    }

    @Test
    @DisplayName("올해 시작은 한국 1월 1일 0시다")
    void startOfYearInKorea() {
        assertThat(UndatedDays.startOfYear(LocalDate.of(2026, 3, 15), KOREA))
                .isEqualTo(Instant.parse("2025-12-31T15:00:00Z"));
    }
}
