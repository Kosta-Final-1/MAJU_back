package web.mvc.maju_back.chat.dto;

/**
 * 임베딩할 대화 묶음 한 개입니다.
 * 메시지 범위(start~end)는 chat_embbed에 저장하고, text는 임베딩 입력으로만 쓰며 저장하지 않습니다.
 */
public record ChatChunk(Long startMessageId, Long endMessageId, int messageCount, String text) {

    /** 대화 원문이 로그에 남지 않도록 text를 가립니다. */
    @Override
    public String toString() {
        return "ChatChunk[startMessageId=" + startMessageId + ", endMessageId=" + endMessageId
                + ", messageCount=" + messageCount + ", text=withheld]";
    }
}
