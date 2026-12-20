package web.mvc.maju_back.chat.ai;

import web.mvc.maju_back.chat.dto.ChatCandidateResult;
import web.mvc.maju_back.chat.dto.ChatCandidateTarget;
import web.mvc.maju_back.chat.dto.ChatContextResponse;

/** 현재 답변을 대신할 후보 생성을 담당합니다. */
public interface ChatCandidateGenerator {

    ChatCandidateResult generate(ChatCandidateTarget target, ChatContextResponse context, int candidateCount);
}
