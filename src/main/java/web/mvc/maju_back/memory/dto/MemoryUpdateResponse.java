package web.mvc.maju_back.memory.dto;

import web.mvc.maju_back.memory.domain.MemoryInfo;

import java.util.Set;

public record MemoryUpdateResponse(
        Long memoryId,
        Set<Long> personaIds, //null이거나 비어 있으면 모든 persona
        String title,
        Set<String> categories,
        String date
) {
    public static MemoryUpdateResponse from(MemoryInfo memoryInfo, Set<Long> personaIds, String date) {
        return new MemoryUpdateResponse(
                memoryInfo.getId(),
                personaIds,
                memoryInfo.getTitle(),
                memoryInfo.getMemoryCategories(),
                date
        );
    }
}
