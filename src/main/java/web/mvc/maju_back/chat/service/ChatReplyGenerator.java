package web.mvc.maju_back.chat.service;

import web.mvc.maju_back.chat.domain.ChatRoom;

public interface ChatReplyGenerator {
    /** 사용자 메시지를 받아 페르소나의 답변 글을 만들어 줍니다. */
    String generate(ChatRoom room, String userContent);
}
