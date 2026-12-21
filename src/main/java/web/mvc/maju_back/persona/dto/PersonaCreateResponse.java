package web.mvc.maju_back.persona.dto;

import java.time.Instant;

import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;

public record PersonaCreateResponse(
        Long personaId,
        PersonaStatus status,
        Instant createdAt
) {

    public static PersonaCreateResponse from(Persona persona) {
        return new PersonaCreateResponse(
                persona.getId(),
                persona.getStatus(),
                persona.getCreatedAt()
        );
    }
}
