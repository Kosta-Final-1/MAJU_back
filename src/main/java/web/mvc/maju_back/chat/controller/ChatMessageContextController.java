package web.mvc.maju_back.chat.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import web.mvc.maju_back.chat.dto.ChatMessageContextResponse;
import web.mvc.maju_back.chat.service.ChatMessageContextService;

@RestController
@RequiredArgsConstructor
public class ChatMessageContextController {
    private final ChatMessageContextService chatMessageContextService;

    /**
     * A-12 검색 위치 주변 대화 조회. 회원 ID는 토큰에서 꺼냅니다.
     */
    @GetMapping("/api/chat-rooms/{roomId}/messages/{messageId}/context")
    public ResponseEntity<ChatMessageContextResponse> getMessageContext(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @PathVariable("messageId") Long messageId,
            @RequestParam(value = "before", defaultValue = "10") int before,
            @RequestParam(value = "after", defaultValue = "10") int after
    ) {
        return ResponseEntity.ok(chatMessageContextService.getMessageContext(Long.valueOf(jwt.getSubject()), roomId, messageId, before, after));
    }
}
