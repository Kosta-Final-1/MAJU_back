package web.mvc.maju_back.chat.dto;

/**
 * M-02 대화 묶음을 만들 때 쓰는 메시지 한 개입니다.
 * 트랜잭션이 끝난 뒤 임베딩 호출과 함께 쓰므로 엔티티 대신 값만 담습니다.
 */
public record ChatChunkMessage(Long messageId, String senderType, String content) {

    /** 대화 원문이 로그에 남지 않도록 content를 가립니다. */
    @Override
    public String toString() {
        return "ChatChunkMessage[messageId=" + messageId + ", senderType=" + senderType + ", content=withheld]";
    }
}
