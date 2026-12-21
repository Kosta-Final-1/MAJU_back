package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatFeedbackCandidate;
import web.mvc.maju_back.chat.domain.ChatMessage;

/** A-14 선택 결과입니다. 원본을 쓰면 selectedCandidateId는 null입니다. */
public record ChatSelectionResponse(String messageId, String selectedCandidateId, String content,
                                    boolean feedbackApplied) {

    public static ChatSelectionResponse of(ChatMessage reply, ChatFeedbackCandidate selected) {
        String messageId = String.valueOf(reply.getId());
        if (selected == null) {
            return new ChatSelectionResponse(messageId, null, reply.getContent(), false);
        }
        return new ChatSelectionResponse(messageId, String.valueOf(selected.getId()), selected.getContent(), true);
    }
}
