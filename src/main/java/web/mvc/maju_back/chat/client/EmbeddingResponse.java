package web.mvc.maju_back.chat.client;

import java.util.List;

/** P-01 임베딩 생성 응답 본문 */
public record EmbeddingResponse(
        int contractVersion,
        String requestId,
        String modelVersion,
        int dimensions,
        List<EmbeddingVector> items
) {
}
