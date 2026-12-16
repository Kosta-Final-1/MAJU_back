package web.mvc.maju_back.chat.dto;

import java.util.List;

/**
 * M-02에서 묶음을 만들 재료입니다. 트랜잭션이 끝난 뒤 임베딩 호출과 함께 쓰므로 값만 담습니다.
 * afterMessageId는 이미 저장된 마지막 묶음의 끝 번호이며, 저장된 묶음이 없으면 0입니다.
 */
public record ChatChunkSource(Long chatRoomId, Long afterMessageId, List<ChatChunkMessage> messages) {

    public ChatChunkSource {
        messages = List.copyOf(messages);
    }
}
