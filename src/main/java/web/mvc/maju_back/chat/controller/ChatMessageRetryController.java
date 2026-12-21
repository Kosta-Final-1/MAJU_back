package web.mvc.maju_back.chat.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import web.mvc.maju_back.chat.dto.ChatMessageRetryResponse;
import web.mvc.maju_back.chat.service.ChatMessageRetryService;

@RestController
@RequiredArgsConstructor
public class ChatMessageRetryController {
    private final ChatMessageRetryService chatMessageRetryService;

    /**
     * A-08 실패한 AI 답변 재처리. 회원 ID는 토큰에서 꺼냅니다.
     */
    @PostMapping("/api/chat-rooms/{roomId}/messages/{messageId}/retry")
    public ResponseEntity<ChatMessageRetryResponse> retry(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @PathVariable("messageId") Long messageId
    ) {
        return ResponseEntity.ok(chatMessageRetryService.retry(Long.valueOf(jwt.getSubject()), roomId, messageId));
    }
}
