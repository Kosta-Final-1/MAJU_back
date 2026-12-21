package web.mvc.maju_back.chat.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.chat.dto.ChatRoomBackgroundRequest;
import web.mvc.maju_back.chat.service.ChatRoomBackgroundService;

/** 대화방 배경 연결 API입니다. 사진 파일은 먼저 POST /api/images로 올립니다. */
@RestController
@RequiredArgsConstructor
public class ChatRoomBackgroundController {

    private final ChatRoomBackgroundService chatRoomBackgroundService;

    /** 배경을 바꾸거나(imageId) 기본 배경으로 되돌립니다(null). 성공하면 204입니다. */
    @PutMapping("/api/chat-rooms/{roomId}/background")
    public ResponseEntity<Void> changeBackground(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @Valid @RequestBody ChatRoomBackgroundRequest request
    ) {
        chatRoomBackgroundService.changeBackground(Long.valueOf(jwt.getSubject()), roomId, request.imageIdValue());
        return ResponseEntity.noContent().build();
    }
}
