package web.mvc.maju_back.notification.service;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Arrays;
import java.util.Optional;

/**
 * 매년 날짜가 같은 공휴일과 기념일이다.
 * 설날·추석처럼 해마다 날짜가 바뀌는 날은 넣지 않는다.
 * 값 이름은 발송 기록 키(HOLIDAY:CHRISTMAS:MORNING)에 저장되므로 한 번 정하면 바꾸지 않는다.
 */
public enum Holiday {

    NEW_YEAR(1, 1, HolidayAudience.ALL),
    VALENTINES_DAY(2, 14, HolidayAudience.ALL),
    WHITE_DAY(3, 14, HolidayAudience.ALL),
    BLACK_DAY(4, 14, HolidayAudience.ALL),
    CHILDRENS_DAY(5, 5, HolidayAudience.ALL),
    PARENTS_DAY(5, 8, HolidayAudience.FAMILY),
    TEACHERS_DAY(5, 15, HolidayAudience.COWORKER),
    LIBERATION_DAY(8, 15, HolidayAudience.ALL),
    HANGUL_DAY(10, 9, HolidayAudience.ALL),
    HALLOWEEN(10, 31, HolidayAudience.ALL),
    PEPERO_DAY(11, 11, HolidayAudience.ALL),
    CHRISTMAS_EVE(12, 24, HolidayAudience.ALL),
    CHRISTMAS(12, 25, HolidayAudience.ALL),
    NEW_YEARS_EVE(12, 31, HolidayAudience.ALL);

    private final MonthDay monthDay;
    private final HolidayAudience audience;

    Holiday(int month, int day, HolidayAudience audience) {
        this.monthDay = MonthDay.of(month, day);
        this.audience = audience;
    }

    /**
     * 오늘이 무슨 날인지 찾는다. 연도는 보지 않고 월·일만 본다.
     * 모든 날짜가 서로 달라서 하루에 공휴일은 많아야 하나다.
     */
    public static Optional<Holiday> on(LocalDate today) {
        MonthDay todayMonthDay = MonthDay.from(today);
        return Arrays.stream(values())
                .filter(holiday -> holiday.monthDay.equals(todayMonthDay))
                .findFirst();
    }

    public MonthDay monthDay() {
        return monthDay;
    }

    public HolidayAudience audience() {
        return audience;
    }
}
