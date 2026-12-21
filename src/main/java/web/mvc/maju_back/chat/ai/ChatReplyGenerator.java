package web.mvc.maju_back.chat.ai;

import web.mvc.maju_back.chat.dto.ChatReplyJob;

public interface ChatReplyGenerator {
    /** 질문과 대화 문맥으로 페르소나의 답변 글을 만들어 줍니다. DB 잠금 밖에서 호출합니다. */
    String generate(ChatReplyJob job);
}
