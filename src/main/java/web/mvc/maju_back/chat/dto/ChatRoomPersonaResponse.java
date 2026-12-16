package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.persona.domain.Persona;

// A-03 상세 응답 안의 대화 상대(페르소나) 정보. status는 ACTIVE, INACTIVE 같은 페르소나 상태 이름
public record ChatRoomPersonaResponse(String personaId, String name, String status) {
    public static ChatRoomPersonaResponse from(Persona persona) {
        return new ChatRoomPersonaResponse(
                String.valueOf(persona.getId()),
                persona.getPersonaInfo().getName(),
                persona.getStatus().name());
    }
}
