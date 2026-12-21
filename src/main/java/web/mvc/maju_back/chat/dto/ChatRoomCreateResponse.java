package web.mvc.maju_back.chat.dto;

// A-01 응답. 번호는 문자열로 보내고, created는 새로 만든 방이면 true
public record ChatRoomCreateResponse(String chatRoomId, String personaId, boolean created) {
}
