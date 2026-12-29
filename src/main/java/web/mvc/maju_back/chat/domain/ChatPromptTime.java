package web.mvc.maju_back.chat.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** 채팅 프롬프트에 넣을 시각과 날짜를 한국 시간 글자로 바꿉니다. */
public final class ChatPromptTime {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy년 M월 d일 EEEE a h시 m분", Locale.KOREAN).withZone(KOREA);
    private static final DateTimeFormatter DATE_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy년 M월 d일 EEEE", Locale.KOREAN).withZone(KOREA);
    private static final DateTimeFormatter DAY_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy년 M월 d일", Locale.KOREAN);

    private ChatPromptTime() {
    }

    /** 예: 2026년 12월 23일 수요일 오후 11시 32분 */
    public static String format(Instant time) {
        return TIME_FORMATTER.format(time);
    }

    /** 예: 2026년 12월 23일 수요일 */
    public static String formatDate(Instant time) {
        return DATE_FORMATTER.format(time);
    }

    /** 한국 시간으로 며칠인지 돌려줍니다. */
    public static LocalDate toDate(Instant time) {
        return LocalDate.ofInstant(time, KOREA);
    }

    /** 기억일처럼 시각이 없는 날짜. 예: 2026년 3월 1일 */
    public static String formatDay(LocalDate day) {
        return DAY_FORMATTER.format(day);
    }
}
