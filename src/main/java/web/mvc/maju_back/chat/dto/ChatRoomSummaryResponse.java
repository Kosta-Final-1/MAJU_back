package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatRoom;

import java.time.Instant;

public record ChatRoomSummaryResponse(String chatRoomId, String personaId, String status, ChatLastMessageResponse lastMessage, Instant updatedAt) {
public static ChatRoomSummaryResponse from(ChatRoom room, ChatLastMessageResponse lastMessage){
    return new ChatRoomSummaryResponse(
            String.valueOf(room.getId()),
            String.valueOf(room.getPersona().getId()),
            room.getStatus(),
            lastMessage,
            room.getUpdatedAt());

    }

}
