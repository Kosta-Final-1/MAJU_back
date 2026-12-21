package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatRoom;

import java.time.Instant;

// A-03 채팅방 상세 응답. lastReadMessageId는 읽음 위치 저장(A-10) 전까지 "0"으로 보냅니다. backgroundImageId는 배경 이미지(없으면 null)
public record ChatRoomDetailResponse(String chatRoomId, ChatRoomPersonaResponse persona, String status, String lastReadMessageId, Instant createdAt,
                                     String backgroundImageId) {
    public static ChatRoomDetailResponse from(ChatRoom room, String lastReadMessageId) {
        return new ChatRoomDetailResponse(
                String.valueOf(room.getId()),
                ChatRoomPersonaResponse.from(room.getPersona()),
                room.getStatus(),
                lastReadMessageId,
                room.getCreatedAt(),
                room.getBackgroundImageId() == null ? null : String.valueOf(room.getBackgroundImageId()));
    }
}
