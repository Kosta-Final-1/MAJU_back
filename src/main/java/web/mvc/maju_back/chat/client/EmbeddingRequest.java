package web.mvc.maju_back.chat.client;

import java.util.List;
import java.util.UUID;

/** P-01 임베딩 생성 요청 본문 */
public record EmbeddingRequest(
        int contractVersion,
        String requestId,
        EmbeddingInputType inputType,
        List<EmbeddingInput> items
) {

    public static final int CONTRACT_VERSION = 1;

    /** items를 바꿀 수 없는 목록으로 복사합니다. */
    public EmbeddingRequest {
        items = List.copyOf(items);
    }

    /** 새 요청 ID를 붙여 현재 계약 버전의 요청을 만듭니다. */
    public static EmbeddingRequest of(EmbeddingInputType inputType, List<EmbeddingInput> items) {
        return new EmbeddingRequest(CONTRACT_VERSION, UUID.randomUUID().toString(), inputType, items);
    }
}
