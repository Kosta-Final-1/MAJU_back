package web.mvc.maju_back.chat.service;

import org.springframework.stereotype.Component;
import web.mvc.maju_back.chat.domain.ChatRoom;

@Component
public class TemporaryChatReplyGenerator implements ChatReplyGenerator {

    @Override
    public String generate(ChatRoom room, String userContent) {
        return "(임시 답변) " + userContent;
    }
}
