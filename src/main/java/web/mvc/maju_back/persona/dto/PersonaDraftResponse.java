package web.mvc.maju_back.persona.dto;

import java.time.Instant;

import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;

public record PersonaDraftResponse(
        Long personaId,
        PersonaStatus status,
        String name,
        String userCallName,
        String relationshipDescription,
        String personalityDescription,
        String speechStyle,
        String backgroundRules,
        Instant updatedAt,
        Long imageId
) {
    /** 이어쓰기 화면이 선택값을 복원할 수 있도록 저장된 문자열을 그대로 반환합니다. */
    public static PersonaDraftResponse from(Persona persona) {
        PersonaInfo info = persona.getPersonaInfo();
        return new PersonaDraftResponse(persona.getId(), persona.getStatus(), info.getName(),
                info.getUserCallName(), info.getRelationshipDescription(), info.getPersonalityDescription(),
                info.getSpeechStyle(), info.getBackgroundRules(), persona.getUpdatedAt(), persona.getImageId());
    }
}
