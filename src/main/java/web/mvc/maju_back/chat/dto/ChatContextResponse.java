package web.mvc.maju_back.chat.dto;

import java.util.List;

import lombok.Builder;

/** M-01 대화 문맥 구성 내부 API의 응답 본문입니다. */
@Builder
public record ChatContextResponse(
        String chatRoomId,
        String personaId,
        RetrievalStatus retrievalStatus,
        List<ChatContextMessage> recentMessages,
        List<ChatContextChunk> relatedChunks,
        String contextText,
        boolean truncated
) {

    /** 목록이 응답 후에 바뀌지 않도록 복사합니다. */
    public ChatContextResponse {
        recentMessages = List.copyOf(recentMessages);
        relatedChunks = List.copyOf(relatedChunks);
    }
}