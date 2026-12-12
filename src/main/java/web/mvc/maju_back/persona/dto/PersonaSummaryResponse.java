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
        Instant updatedAt
) {
    /**
     * 목록 카드에 필요한 요약 정보만 꺼내고, 말투,배경 설정 전문은 상세조회
     */
    public static PersonaSummaryResponse from(Persona persona) {
        PersonaInfo personaInfo = persona.getPersonaInfo();
        return new PersonaSummaryResponse(
                persona.getId(),
                personaInfo.getName(),
                personaInfo.getRelationshipDescription(),
                personaInfo.getPersonalityDescription(),
                persona.getStatus(),
                persona.getUpdatedAt()
        );
    }
}
