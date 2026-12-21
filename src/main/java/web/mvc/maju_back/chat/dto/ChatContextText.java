package web.mvc.maju_back.chat.dto;

import java.util.List;

/**
 * 입력 예산을 적용한 M-01 참고 자료입니다.
 * includedChunks는 contextText에 실제로 들어간 묶음(관련도 높은 순서), truncated는 예산 때문에 빠지거나 잘린 것이 있었는지입니다.
 */
public record ChatContextText(List<ChatContextChunk> includedChunks, String text, boolean truncated) {

    public ChatContextText {
        includedChunks = List.copyOf(includedChunks);
    }
}
