package web.mvc.maju_back.memory.dto;

import web.mvc.maju_back.memory.domain.MemoryInfo;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

public record MemorySummaryResponse(
        Long memoryId,
        String title,
        Set<String> categories,
        String date, //"2026-03-01" 또는 "오래전 봄 언젠가"
        boolean exactDate, //true: 정확한 날짜, false: 대략적인 날짜
        Set<Long> personaIds, //비어 있으면 모든 persona
        Instant createdAt
) {
    public static MemorySummaryResponse from(MemoryInfo memoryInfo, Set<Long> personaIds,
                                             String date, boolean exactDate) {
        return new MemorySummaryResponse(
                memoryInfo.getId(),
                memoryInfo.getTitle(),
                new HashSet<>(memoryInfo.getMemoryCategories()),
                date,
                exactDate,
                personaIds,
                memoryInfo.getCreatedAt()
        );
    }
}
