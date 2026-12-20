package web.mvc.maju_back.chat.ai;

import web.mvc.maju_back.chat.dto.ChatCandidateResult;
import web.mvc.maju_back.chat.dto.ChatCandidateTarget;
import web.mvc.maju_back.chat.dto.ChatContextResponse;

/** 현재 답변을 대신할 후보 생성을 담당합니다. */
public interface ChatCandidateGenerator {

    /** feedback은 사용자의 수정 의견이며, 의견 없이 다시 생성할 때는 null입니다. */
    ChatCandidateResult generate(
            ChatCandidateTarget target, ChatContextResponse context, int candidateCount, String feedback);
}
