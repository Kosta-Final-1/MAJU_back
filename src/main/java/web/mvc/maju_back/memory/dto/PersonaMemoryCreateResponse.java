package web.mvc.maju_back.memory.dto;

import java.util.Set;

public record PersonaMemoryCreateResponse(
        Long id,
        Long personaId,
        String title,
        Set<String> categories,
        String date

) {
}
