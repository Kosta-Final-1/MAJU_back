package web.mvc.maju_back.notification.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 날짜 없는 기억은 기억을 남긴 날(created_at)이 매년 돌아오면 보낸다. 그 날짜 계산을 모은다.
 *
 * created_at은 시각이라, DB에서 월·일을 꺼내면 DB 접속 시간대(설정이 없어 UTC일 수 있음)로 계산된다.
 * 그러면 한국 새벽 0~9시에 남긴 기억이 하루 전 날짜가 된다. 공용 설정을 바꾸지 않으려고 두 번 거른다.
 * 1) DB에서는 어제·오늘·내일 월·일로 넉넉하게 찾는다. 시간대 차이는 하루를 넘지 않는다.
 * 2) 자바에서 한국 날짜로 바꿔 오늘과 정확히 같은지 본다.
 */
public final class UndatedDays {

    // 윤년(2024) 하나와 평년(2025) 하나다. 기억을 남긴 해가 윤년인지 평년인지에 따라 3월 1일의 "어제"가 2월 29일이기도, 28일이기도 해서 둘 다 본다.
    private static final List<Integer> LEAP_AND_COMMON_YEARS = List.of(2024, 2025);

    private UndatedDays() {
    }

    /** DB에서 넉넉하게 찾을 월 목록이다. 어제·오늘·내일의 월이다(윤년·평년 둘 다). */
    public static Set<Integer> candidateMonths(LocalDate today) {
        Set<Integer> months = new TreeSet<>();
        for (LocalDate date : window(today)) {
            months.add(date.getMonthValue());
        }
        return months;
    }

    /**
     * DB에서 넉넉하게 찾을 일 목록이다. 어제·오늘·내일의 일이다(윤년·평년 둘 다).
     * 예: 3월 1일에는 28일과 29일을 모두 넣는다. 평년인 올해 3월 1일이라도, 윤년에 한국 3월 1일 새벽에 남긴 기억은 UTC로 2월 29일이라서다.
     * 윤년이 아닌 해의 2월 28일에는 29일도 넣는다(AnniversaryDays와 같은 규칙). 2월 29일에 남긴 기억도 찾게 한다.
     */
    public static Set<Integer> candidateDays(LocalDate today) {
        Set<Integer> days = new TreeSet<>(AnniversaryDays.of(today));
        for (LocalDate date : window(today)) {
            days.add(date.getDayOfMonth());
        }
        return days;
    }

    /**
     * 올해 1월 1일 0시(한국)다. 이보다 먼저 남긴 기억만 찾는다.
     * 올해 남긴 기억에 "예전에 남겨 둔 기억"이라고 보내면 어색해서, 최소 한 해가 지나야 보낸다.
     */
    public static Instant startOfYear(LocalDate today, ZoneId zone) {
        return today.withDayOfYear(1).atStartOfDay(zone).toInstant();
    }

    /**
     * 기억을 남긴 시각을 한국 날짜로 바꿔, 오늘이 그 기억을 남긴 날인지 본다. 연도는 보지 않는다.
     * 2월 29일에 남긴 기억은 윤년이 아닌 해에 2월 28일에 보낸다.
     */
    public static boolean isToday(Instant createdAt, LocalDate today, ZoneId zone) {
        LocalDate created = createdAt.atZone(zone).toLocalDate();
        return created.getMonth() == today.getMonth()
                && AnniversaryDays.of(today).contains(created.getDayOfMonth());
    }

    // 오늘의 월·일을 윤년과 평년에 각각 놓고 어제·오늘·내일을 모은다. 2월 29일은 평년에서 2월 28일이 된다.
    private static List<LocalDate> window(LocalDate today) {
        List<LocalDate> dates = new ArrayList<>();
        for (int year : LEAP_AND_COMMON_YEARS) {
            LocalDate sameDay = today.withYear(year);
            dates.addAll(List.of(sameDay.minusDays(1), sameDay, sameDay.plusDays(1)));
        }
        return dates;
    }
}
