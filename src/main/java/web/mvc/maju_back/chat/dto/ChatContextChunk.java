package web.mvc.maju_back.chat.dto;

import lombok.Builder;

/**
 * M-01 응답에서 질문과 관련된 과거 대화 묶음 한 개입니다.
 * content는 chat_embbed에 저장된 값이 아니라, 메시지 범위로 원문을 다시 조회해 만든 문자열입니다.
 */
@Builder
public record ChatContextChunk(
        String chunkId,
        String startMessageId,
        String endMessageId,
        String content,
        double score
) {
}