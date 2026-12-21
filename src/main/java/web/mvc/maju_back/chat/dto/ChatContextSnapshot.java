package web.mvc.maju_back.chat.dto;

import java.util.List;

/**
 * M-01 문맥 구성에 필요한 DB 읽기 결과입니다.
 * 트랜잭션이 끝난 뒤에 쓰므로 엔티티 대신 필요한 값만 담습니다.
 */
public record ChatContextSnapshot(
        String chatRoomId,
        String personaId,
        List<ChatContextMessage> recentMessages
) {

    /** 최근 대화 목록을 바꿀 수 없는 복사본으로 보관합니다. */
    public ChatContextSnapshot {
        recentMessages = List.copyOf(recentMessages);
    }
}
