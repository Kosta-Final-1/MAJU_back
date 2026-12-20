package web.mvc.maju_back.chat.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.Mapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import web.mvc.maju_back.chat.dto.ChatMessageDetailResponse;
import web.mvc.maju_back.chat.dto.ChatMessageListResponse;
import web.mvc.maju_back.chat.dto.ChatMessageSearchResponse;
import web.mvc.maju_back.chat.dto.ChatMessageSendRequest;
import web.mvc.maju_back.chat.dto.ChatMessageSendResponse;
import web.mvc.maju_back.chat.dto.ChatReadRequest;
import web.mvc.maju_back.chat.dto.ChatReadResponse;
import web.mvc.maju_back.chat.service.ChatMessageService;

@RestController
@RequiredArgsConstructor
public class ChatMessageController {
    private final ChatMessageService chatMessageService;

    /**
     * A-05 대화 내역 조회. 회원 ID는 토큰에서 꺼냅니다.
     */
    @GetMapping("/api/chat-rooms/{roomId}/messages")
    public ResponseEntity<ChatMessageListResponse> getMessages(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @RequestParam(value = "beforeMessageId", required = false) String beforeMessageId,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(chatMessageService.getMessages(Long.valueOf(jwt.getSubject()), roomId, beforeMessageId, cursor, size));
    }

    /**
     * A-06 메시지 전송. 회원 ID는 토큰에서 꺼냅니다.
     */
    @PostMapping("/api/chat-rooms/{roomId}/messages")
    public ResponseEntity<ChatMessageSendResponse> sendMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @RequestBody ChatMessageSendRequest request
    ) {
        ChatMessageSendResponse response =
                chatMessageService.sendMessage(Long.valueOf(jwt.getSubject()), roomId, request);
        return ResponseEntity.status(201).body(response);
    }

    /**
     * A-09 실패 메시지 삭제. 성공하면 204(본문 없음). 회원 ID는 토큰에서 꺼냅니다.
     */
    @DeleteMapping("/api/chat-rooms/{roomId}/messages/{messageId}")
    public ResponseEntity<Void> deleteMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @PathVariable("messageId") Long messageId
    ) {
        chatMessageService.deleteMessage(Long.valueOf(jwt.getSubject()), roomId, messageId);
        return ResponseEntity.noContent().build();
    }

    /**
     * A-07 AI 답변 메시지 한 개 조회. 회원 ID는 토큰에서 꺼냅니다.
     */
    @GetMapping("/api/chat-rooms/{roomId}/messages/{messageId}")
    public ResponseEntity<ChatMessageDetailResponse> getMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @PathVariable("messageId") Long messageId
    ) {
        return ResponseEntity.ok(chatMessageService.getMessage(Long.valueOf(jwt.getSubject()), roomId, messageId));
    }

    @PatchMapping("/api/chat-rooms/{roomId}/read")
    public ResponseEntity<ChatReadResponse> markRead(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @RequestBody ChatReadRequest request
    ) {
        Long memberId = Long.valueOf(jwt.getSubject());
        return ResponseEntity.ok(chatMessageService.markRead(memberId, roomId, request));
    }
    /** A-11 대화 키워드 검색. 회원 ID는 토큰에서 꺼냅니다. */
    @GetMapping("/api/chat-rooms/{roomId}/messages/search")
    public ResponseEntity<ChatMessageSearchResponse> searchMessages(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "size", defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(chatMessageService.searchMessages(Long.valueOf(jwt.getSubject()), roomId, keyword, cursor, size));
    }
}
