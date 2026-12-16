package web.mvc.maju_back.chat.controller;


import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import web.mvc.maju_back.chat.dto.ChatRoomCreateResponse;
import web.mvc.maju_back.chat.dto.ChatRoomDetailResponse;
import web.mvc.maju_back.chat.dto.ChatRoomListResponse;
import web.mvc.maju_back.chat.dto.ChatRoomSummaryResponse;
import web.mvc.maju_back.chat.service.ChatRoomService;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class ChatRoomController {
    private final ChatRoomService chatRoomService;

    /** A-01 채팅방 생성·기존 방 재사용. 새 방이면 201, 기존 방이면 200. 회원 ID는 토큰에서 꺼냅니다. */
    @PostMapping("/api/personas/{personaId}/chat-rooms")
    public ResponseEntity<ChatRoomCreateResponse> createChatRoom(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("personaId") Long personaId
    ) {
        ChatRoomCreateResponse response = chatRoomService.create(Long.valueOf(jwt.getSubject()), personaId);
       if (response.created()){
           return ResponseEntity.status(201).body(response);
       }
    return ResponseEntity.status(200).body(response);
    }
    /** A-02 채팅방 목록 조회. cursor가 없으면 첫 페이지, size 기본 20. 회원 ID는 토큰에서 꺼냅니다. */
    @GetMapping("/api/chat-rooms")
    public ResponseEntity<ChatRoomListResponse> getChatRooms(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(chatRoomService.getRooms(Long.valueOf(jwt.getSubject()), cursor, size));
    }
    /** A-03 채팅방 상세 조회. 회원 ID는 토큰에서 꺼냅니다. */
    @GetMapping("/api/chat-rooms/{roomId}")
    public ResponseEntity<ChatRoomDetailResponse> getChatRoom(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId
    ) {
        return ResponseEntity.ok(chatRoomService.getRoom(Long.valueOf(jwt.getSubject()), roomId));
    }
}
