package web.mvc.maju_back.memory.dto;

import web.mvc.maju_back.memory.domain.constant.Season;
import web.mvc.maju_back.memory.domain.constant.YearApprox;

import java.time.LocalDate;

public interface MemoryDate {

    Integer year();
    YearApprox yearApprox();
    Integer month();
    Season season();
    Integer day();

    //인터페이스 내에서 구현내용이 있을 경우 default를 붙인다
    //연월일이 모두 숫자면 exact
    default boolean hasExactDate() {
        return year() != null && month() != null && day() != null;
    }

    //연월일 숫자 3개를 LocalDate 타입의 2026-03-01로
    default LocalDate toExactDate() {
        return LocalDate.of(year(), month(), day());
    }

    //대략적인 날짜면 글자로
    default String toApproxText() {
        String y = year() != null ? year() + "년" : yearApprox().getYearLabel();
        String m = month() != null ? month() + "월" : season().getSeasonName();
        String d = day() != null ? day() + "일" : "언젠가";
        return y + " " + m + " " + d; //"오래전 봄 언젠가 "
    }

    //응답할때 보여줄 글자
    default String toDateText() {
        return hasExactDate() ? toExactDate().toString() : toApproxText();
    }

}
