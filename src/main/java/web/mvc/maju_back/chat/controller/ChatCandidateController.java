package web.mvc.maju_back.chat.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import web.mvc.maju_back.chat.dto.ChatCandidateListResponse;
import web.mvc.maju_back.chat.dto.ChatFeedbackRequest;
import web.mvc.maju_back.chat.dto.ChatRegenerateRequest;
import web.mvc.maju_back.chat.service.ChatCandidateService;

@RestController
@RequiredArgsConstructor
public class ChatCandidateController {

    private final ChatCandidateService chatCandidateService;

    /**
     * A-13 마지막 응답 후보 재생성. 본문을 생략하면 후보를 1개 만듭니다.
     */
    @PostMapping("/api/chat-rooms/{roomId}/messages/{messageId}/regenerate")
    public ResponseEntity<ChatCandidateListResponse> regenerate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @PathVariable("messageId") Long messageId,
            @Valid @RequestBody(required = false) ChatRegenerateRequest request
    ) {
        int candidateCount = request == null
                ? ChatRegenerateRequest.DEFAULT_CANDIDATE_COUNT
                : request.candidateCount();
        return ResponseEntity.ok(chatCandidateService.regenerate(
                Long.valueOf(jwt.getSubject()), roomId, messageId, candidateCount));
    }

    /**
     * A-15 피드백 기반 수정 후보 생성. 후보를 선택하는 것은 A-14에서 따로 합니다.
     */
    @PostMapping("/api/chat-rooms/{roomId}/messages/{messageId}/feedback")
    public ResponseEntity<ChatCandidateListResponse> reviseByFeedback(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("roomId") Long roomId,
            @PathVariable("messageId") Long messageId,
            @Valid @RequestBody ChatFeedbackRequest request
    ) {
        return ResponseEntity.ok(chatCandidateService.reviseByFeedback(
                Long.valueOf(jwt.getSubject()), roomId, messageId, request.feedback(), request.candidateCount()));
    }
}
