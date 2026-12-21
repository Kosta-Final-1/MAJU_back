package web.mvc.maju_back.chat.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import web.mvc.maju_back.chat.dto.ChatSelectionRequest;
import web.mvc.maju_back.chat.dto.ChatSelectionResponse;
import web.mvc.maju_back.chat.service.ChatSelectionService;

@RestController
@RequiredArgsConstructor
public class ChatSelectionController {

    private final ChatSelectionService chatSelectionService;

    /**
     * A-14 현재 응답 후보 선택. candidateId가 null이면 원본으로 되돌립니다.
     */
    @PatchMapping("/api/chat-rooms/{roomId}/messages/{messageId}/selection")
    public ResponseEntity<ChatSelectionResponse> select(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @PathVariable("messageId") Long messageId,
            @Valid @RequestBody ChatSelectionRequest request
    ) {
        return ResponseEntity.ok(chatSelectionService.select(Long.valueOf(jwt.getSubject()), roomId, messageId,
                request.candidateIdValue(), request.selectionReason()));
    }
}
