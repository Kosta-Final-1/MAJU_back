package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatRoom;

import java.time.Instant;

// A-02 목록의 방 하나. lastReadMessageId는 읽음 위치, unreadCount는 읽음 위치 이후 완료된 페르소나 답변 개수
public record ChatRoomSummaryResponse(String chatRoomId, String personaId, String status, String lastReadMessageId, ChatLastMessageResponse lastMessage, long unreadCount, Instant updatedAt) {
        public static ChatRoomSummaryResponse from (ChatRoom room, String lastReadMessageId, ChatLastMessageResponse lastMessage,long unreadCount){
            return new ChatRoomSummaryResponse(
                    String.valueOf(room.getId()),
                    String.valueOf(room.getPersona().getId()),
                    room.getStatus(),
                    lastReadMessageId,
                    lastMessage,
                    unreadCount,
                    room.getUpdatedAt());
        }
    }

