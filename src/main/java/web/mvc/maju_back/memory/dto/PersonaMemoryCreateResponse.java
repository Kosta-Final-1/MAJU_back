package web.mvc.maju_back.memory.dto;

import web.mvc.maju_back.memory.domain.MemoryInfo;

import java.util.Set;

public record PersonaMemoryCreateResponse(
        Long memoryId,
        Long personaId,
        String title,
        Set<String> categories,
        String date

) {
    public static PersonaMemoryCreateResponse from(MemoryInfo memoryInfo, Long personaId, String date) {
        return new PersonaMemoryCreateResponse(
                memoryInfo.getId(),
                personaId,
                memoryInfo.getTitle(),
                memoryInfo.getMemoryCategories(),
                date
        );
    }
}
