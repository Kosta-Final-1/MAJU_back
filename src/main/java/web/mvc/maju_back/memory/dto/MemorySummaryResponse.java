package web.mvc.maju_back.memory.dto;

import web.mvc.maju_back.memory.domain.MemoryInfo;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record MemorySummaryResponse(
        Long memoryId,
        String title,
        Set<String> categories,
        String date, //"2026-03-01" 또는 "오래전 봄 언젠가"
        boolean exactDate, //true: 정확한 날짜, false: 대략적인 날짜
        boolean allPersonas, //true: 모든 persona
        List<PersonaSummary> personas, //allPersonas가 true면 비어 있음
        Instant createdAt
) {
    //MemorySummaryResponse 안에서만 사용하는 작은 부품 -> 즉, 페르소나 한개
    public record PersonaSummary(Long personaId, String name) {
    }

    public static MemorySummaryResponse from(MemoryInfo memoryInfo, boolean allPersonas,
                                             List<PersonaSummary> personas,
                                             String date, boolean exactDate) {
        return new MemorySummaryResponse(
                memoryInfo.getId(),
                memoryInfo.getTitle(),
                new HashSet<>(memoryInfo.getMemoryCategories()),
                date,
                exactDate,
                allPersonas,
                personas,
                memoryInfo.getCreatedAt()
        );
    }
}
