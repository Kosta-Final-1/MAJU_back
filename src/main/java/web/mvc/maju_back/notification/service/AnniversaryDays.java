package web.mvc.maju_back.notification.service;

import java.time.LocalDate;
import java.time.Month;
import java.util.List;

/** 오늘 날짜로 찾을 기념일의 "일" 목록을 만든다. */
public final class AnniversaryDays {

    private AnniversaryDays() {
    }

    /**
     * 보통은 오늘 일 하나다.
     * 윤년이 아닌 해의 2월 28일에는 29일도 넣는다. 2월 29일 기념일이 4년에 한 번만 오지 않게 하려는 것이다.
     */
    public static List<Integer> of(LocalDate today) {
        if (today.getMonth() == Month.FEBRUARY && today.getDayOfMonth() == 28 && !today.isLeapYear()) {
            return List.of(28, 29);
        }
        return List.of(today.getDayOfMonth());
    }
}
