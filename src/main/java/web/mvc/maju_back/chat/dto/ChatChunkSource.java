package web.mvc.maju_back.chat.dto;

import java.util.List;

/**
 * M-02에서 묶음을 만들 재료입니다. 트랜잭션이 끝난 뒤 임베딩 호출과 함께 쓰므로 값만 담습니다.
 * closedRange가 true면 뒤에 이미 저장된 묶음이 있는 빈 구간이라 더 쌓일 메시지가 없으므로, 20개 미만이어도 묶습니다.
 */
public record ChatChunkSource(Long chatRoomId, List<ChatChunkMessage> messages, boolean closedRange) {

    public ChatChunkSource {
        messages = List.copyOf(messages);
    }
}
