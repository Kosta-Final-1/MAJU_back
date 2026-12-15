package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatRoom;

import java.time.Instant;

// A-02 목록의 방 하나. lastReadMessageId, unreadCount는 읽음 처리(A-10) 이후 추가 예정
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
