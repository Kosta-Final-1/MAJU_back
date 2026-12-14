package web.mvc.maju_back.chat.controller;


import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import web.mvc.maju_back.chat.dto.ChatRoomCreateResponse;
import web.mvc.maju_back.chat.service.ChatRoomService;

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
}
