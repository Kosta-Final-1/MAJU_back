package web.mvc.maju_back.chat.exception;

/** 페르소나 답장을 만들지 못했을 때 던집니다. 답변 행은 실패(status=false) 상태로 남습니다. */
public class ChatReplyFailedException extends RuntimeException {
    public ChatReplyFailedException() {
        super("답장을 만들지 못했습니다.");
    }
}
