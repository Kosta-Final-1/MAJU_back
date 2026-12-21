package web.mvc.maju_back.chat.dto;

/**
 * 잠금 밖에서 페르소나 답장을 만들 때 필요한 값입니다.
 * 트랜잭션이 끝난 뒤에 쓰므로 엔티티 대신 값만 담습니다.
 */
public record ChatReplyJob(
        Long memberId,
        Long roomId,
        Long questionMessageId,
        Long replyMessageId,
        String question,
        ChatReplyPersona persona
) {
}
