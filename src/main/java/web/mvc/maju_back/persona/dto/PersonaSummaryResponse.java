package web.mvc.maju_back.persona.dto;

import java.time.Instant;

import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;

public record PersonaSummaryResponse(
        Long personaId,
        String name,
        String relationshipDescription,
        String personalityDescription,
        PersonaStatus status,
        Instant updatedAt,
        Long imageId
) {
    /**
     * 목록 카드에 보여 줄 이름·관계·성격만 담는다. 말투나 배경 설정 같은 긴 내용은 상세 조회에서 받는다.
     */
    public static PersonaSummaryResponse from(Persona persona) {
        return from(persona, persona.getStatus());
    }

    public static PersonaSummaryResponse from(Persona persona, PersonaStatus status) {
        PersonaInfo personaInfo = persona.getPersonaInfo();
        return new PersonaSummaryResponse(
                persona.getId(),
                personaInfo.getName(),
                personaInfo.getRelationshipDescription(),
                personaInfo.getPersonalityDescription(),
                status,
                persona.getUpdatedAt(),
                persona.getImageId()
        );
    }
}
