package web.mvc.maju_back.persona.dto;

import java.time.Instant;

import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;

public record PersonaDraftResponse(
        Long personaId,
        PersonaStatus status,
        Long categoryId,
        String name,
        String userCallName,
        String relationshipDescription,
        String personalityDescription,
        String speechStyle,
        String backgroundRules,
        Instant updatedAt
) {
    /** 저장된 폼과 상태를 응답으로 변환합니다. 직접 입력한 관계는 설명을 반환하고 카테고리 ID는 비워 둡니다. */
    public static PersonaDraftResponse from(Persona persona) {
        PersonaInfo info = persona.getPersonaInfo();
        Long categoryId = info.getCategory() == null ? null : info.getCategory().getId();
        return new PersonaDraftResponse(persona.getId(), persona.getStatus(), categoryId, info.getName(),
                info.getUserCallName(), info.getRelationshipDescription(), info.getPersonalityDescription(),
                info.getSpeechStyle(), info.getBackgroundRules(), persona.getUpdatedAt());
    }
}
