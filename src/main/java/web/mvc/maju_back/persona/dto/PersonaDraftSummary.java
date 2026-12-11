package web.mvc.maju_back.persona.dto;

import java.time.Instant;

import web.mvc.maju_back.persona.domain.Persona;

public record PersonaDraftSummary(Long personaId, String name, Instant updatedAt) {
    /** 목록에서 초안을 식별하고 고르는 데 필요한 ID, 이름, 수정 시각만 추출합니다. */
    public static PersonaDraftSummary from(Persona persona) {
        return new PersonaDraftSummary(persona.getId(), persona.getPersonaInfo().getName(), persona.getUpdatedAt());
    }
}
