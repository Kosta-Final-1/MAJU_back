package web.mvc.maju_back.chat.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import web.mvc.maju_back.chat.ai.ChatCandidateGenerator;
import web.mvc.maju_back.chat.dto.ChatCandidateDraft;
import web.mvc.maju_back.chat.dto.ChatCandidateListResponse;
import web.mvc.maju_back.chat.dto.ChatCandidateResult;
import web.mvc.maju_back.chat.dto.ChatCandidateTarget;
import web.mvc.maju_back.chat.dto.ChatContextRequest;
import web.mvc.maju_back.chat.dto.ChatContextResponse;
import web.mvc.maju_back.chat.exception.LlmOutputInvalidException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 답변 후보를 만드는 순서를 정합니다.
 * AI 응답을 기다리는 동안 DB 연결을 잡지 않도록 이 클래스에는 @Transactional을 붙이지 않습니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatCandidateService {

    // AI가 반영사유를 비워 보냈을 때 저장할 문구. DB 컬럼이 NOT NULL이다.
    private static final String DEFAULT_REASON = "현재 답변과 다른 표현으로 다시 생성함";

    private final ChatCandidateStore chatCandidateStore;
    private final ChatContextService chatContextService;
    private final ChatCandidateGenerator chatCandidateGenerator;

    /**
     * A-13 마지막 AI 답변의 대체 후보를 만들어 저장합니다. 후보를 자동으로 선택하지는 않습니다.
     */
    public ChatCandidateListResponse regenerate(Long memberId, Long roomId, Long messageId, int candidateCount) {
        ChatCandidateTarget target = chatCandidateStore.readTarget(memberId, roomId, messageId);

        ChatContextResponse context = chatContextService.buildContext(roomId, new ChatContextRequest(
                String.valueOf(memberId), String.valueOf(target.questionMessageId()), target.question(), null));

        List<ChatCandidateDraft> drafts = generateDrafts(messageId, target, context, candidateCount);

        return new ChatCandidateListResponse(
                String.valueOf(messageId),
                chatCandidateStore.save(memberId, roomId, messageId, drafts));
    }

    private List<ChatCandidateDraft> generateDrafts(
            Long messageId, ChatCandidateTarget target, ChatContextResponse context, int candidateCount) {
        ChatCandidateResult result;
        try {
            result = chatCandidateGenerator.generate(target, context, candidateCount, null);
        } catch (RuntimeException e) {
            log.error("답변 후보 생성 실패 messageId={}", messageId, e);
            throw new LlmOutputInvalidException("답변 후보를 만들지 못했습니다.");
        }

        List<ChatCandidateDraft> drafts = usableDrafts(result, target.currentReply(), candidateCount);
        if (drafts.isEmpty()) {
            log.error("쓸 수 있는 답변 후보가 없음 messageId={}", messageId);
            throw new LlmOutputInvalidException("쓸 수 있는 답변 후보가 없습니다.");
        }
        return drafts;
    }

    // 빈 후보, 현재 답변과 같은 후보, 서로 같은 후보를 빼고 요청한 개수까지만 남긴다.
    private List<ChatCandidateDraft> usableDrafts(ChatCandidateResult result, String currentReply, int candidateCount) {
        List<ChatCandidateDraft> drafts = new ArrayList<>();
        if (result == null || result.candidates() == null) {
            return drafts;
        }

        Set<String> usedContents = new HashSet<>();
        usedContents.add(currentReply.strip());
        for (ChatCandidateDraft draft : result.candidates()) {
            if (drafts.size() == candidateCount) {
                break;
            }
            if (draft == null || draft.content() == null || draft.content().isBlank()) {
                continue;
            }
            String content = draft.content().strip();
            if (usedContents.add(content)) {
                drafts.add(new ChatCandidateDraft(content, reasonOrDefault(draft.reason())));
            }
        }
        return drafts;
    }

    private String reasonOrDefault(String reason) {
        return reason == null || reason.isBlank() ? DEFAULT_REASON : reason.strip();
    }
}
