package web.mvc.maju_back.notification.ai;

import java.util.Optional;

/** 고정 알림 문구를 페르소나 말투로 다시 쓰는 부품이다. */
public interface PushTextWriter {

    /**
     * 페르소나 말투로 다시 쓴 문구를 돌려준다.
     * AI 호출이 실패하거나 쓸 수 없는 결과면 비어 있다. 그때는 부르는 쪽이 고정 문구를 쓴다.
     */
    Optional<String> write(PushTextRequest request);
}
