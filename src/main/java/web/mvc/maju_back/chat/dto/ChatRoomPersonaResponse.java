package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.persona.domain.Persona;

// A-03 상세 응답 안의 대화 상대(페르소나) 정보. status는 ACTIVE, INACTIVE 같은 페르소나 상태 이름, imageId는 프로필 사진(없으면 null)
public record ChatRoomPersonaResponse(String personaId, String name, String status, String imageId) {
    public static ChatRoomPersonaResponse from(Persona persona) {
        return new ChatRoomPersonaResponse(
                String.valueOf(persona.getId()),
                persona.getPersonaInfo().getName(),
                persona.getStatus().name(),
                persona.getImageId() == null ? null : String.valueOf(persona.getImageId()));
    }
}
