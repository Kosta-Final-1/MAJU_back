package web.mvc.maju_back.memory.dto;

import web.mvc.maju_back.memory.domain.MemoryInfo;
import web.mvc.maju_back.memory.domain.constant.Season;
import web.mvc.maju_back.memory.domain.constant.YearApprox;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public record MemoryDetailResponse(
        Long memoryId,
        String subject, //USER: 나에 대한 기억, PERSONA: 페르소나에 대한 기억
        Set<Long> personaIds, //비어 있으면 모든 persona
        String title,
        String content,
        Set<String> categories,
        String date, //화면 표시용: "2026-03-01" 또는 "오래전 봄 언젠가"

        //수정 화면을 채우기 위한 칸별 날짜. 수정 요청의 필드 이름과 같다
        Integer year,
        YearApprox yearApprox,
        Integer month,
        Season season,
        Integer day,

        Instant createdAt,
        Instant updatedAt
) {
    //정확한 날짜의 기억: LocalDate에서 연/월/일을 꺼낸다
    public static MemoryDetailResponse ofExact(MemoryInfo memoryInfo, String subject,
                                               Set<Long> personaIds, LocalDate date) {
        return new MemoryDetailResponse(
                memoryInfo.getId(),
                subject,
                personaIds,
                memoryInfo.getTitle(),
                memoryInfo.getContent(),
                new HashSet<>(memoryInfo.getMemoryCategories()),
                date.toString(),
                date.getYear(), null,
                date.getMonthValue(), null,
                date.getDayOfMonth(),
                memoryInfo.getCreatedAt(),
                memoryInfo.getUpdatedAt()
        );
    }

    //대략적인 날짜의 기억: "오래전 봄 언젠가" 같은 글자를 연/월/일 칸으로 다시 나눈다
    public static MemoryDetailResponse ofApprox(MemoryInfo memoryInfo, String subject,
                                                Set<Long> personaIds, String date) {
        String[] words = date.split(" ");
        String dayWord = words[words.length - 1];   //"언젠가" 또는 "5일"
        String monthWord = words[words.length - 2]; //"봄" 또는 "3월"
        //"먼 훗날"처럼 띄어쓰기가 있을 수 있어서, 뒤의 두 단어를 뺀 나머지를 모두 연도로 본다
        String yearWord = String.join(" ", Arrays.copyOf(words, words.length - 2));

        Integer year = yearWord.endsWith("년") ? Integer.valueOf(yearWord.replace("년", "")) : null;
        Integer month = monthWord.endsWith("월") ? Integer.valueOf(monthWord.replace("월", "")) : null;
        Integer day = dayWord.endsWith("일") ? Integer.valueOf(dayWord.replace("일", "")) : null;

        YearApprox yearApprox = null;
        for (YearApprox value : YearApprox.values()) {
            if (value.getYearLabel().equals(yearWord)) {
                yearApprox = value;
            }
        }

        Season season = null;
        for (Season value : Season.values()) {
            if (value.getSeasonName().equals(monthWord)) {
                season = value;
            }
        }

        return new MemoryDetailResponse(
                memoryInfo.getId(),
                subject,
                personaIds,
                memoryInfo.getTitle(),
                memoryInfo.getContent(),
                new HashSet<>(memoryInfo.getMemoryCategories()),
                date,
                year, yearApprox,
                month, season,
                day,
                memoryInfo.getCreatedAt(),
                memoryInfo.getUpdatedAt()
        );
    }
}
