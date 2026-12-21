package web.mvc.maju_back.persona.dto;

import java.time.Instant;

import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;

public record PersonaDetailResponse(
        Long personaId,
        PersonaStatus status,
        String name,
        String userCallName,
        String relationshipDescription,
        String personalityDescription,
        String speechStyle,
        String backgroundRules,
        Instant createdAt,
        Instant updatedAt,
        Long imageId
) {
    public static PersonaDetailResponse from(Persona persona) {
        PersonaInfo personaInfo = persona.getPersonaInfo();
        return new PersonaDetailResponse(
                persona.getId(),
                persona.getStatus(),
                personaInfo.getName(),
                personaInfo.getUserCallName(),
                personaInfo.getRelationshipDescription(),
                personaInfo.getPersonalityDescription(),
                personaInfo.getSpeechStyle(),
                personaInfo.getBackgroundRules(),
                persona.getCreatedAt(),
                persona.getUpdatedAt(),
                persona.getImageId()
        );
    }
}
