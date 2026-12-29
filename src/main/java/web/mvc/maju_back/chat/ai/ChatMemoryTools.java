package web.mvc.maju_back.chat.ai;

import java.util.Map;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

import web.mvc.maju_back.chat.service.ChatMemoryReader;

/**
 * 답장을 만드는 LLM이 필요할 때 직접 호출하는 기억일 조회 도구입니다.
 * 페르소나 ID는 LLM이 정하지 못하도록 도구 인자가 아니라 서버가 넣은 ToolContext에서 꺼냅니다.
 */
@Component
@RequiredArgsConstructor
public class ChatMemoryTools {

    private static final String PERSONA_ID_KEY = "personaId";
    private static final String NO_MEMORY = "(기억일 없음)";

    private final ChatMemoryReader chatMemoryReader;

    /** 도구를 등록할 때 함께 넘길 값입니다. 소유를 확인한 페르소나 ID만 넘겨야 합니다. */
    static Map<String, Object> contextOf(Long personaId) {
        return Map.of(PERSONA_ID_KEY, personaId);
    }

    @Tool(name = "getMemoryDays", description = "인물의 날과 사용자의 날로 저장된 기억일(생일, 기념일, 약속, 추억 등)을 모두 조회한다. "
            + "사용자가 날짜, 기념일, 함께한 추억을 묻거나 말해서 저장된 기억일을 확인해야 할 때 호출한다. "
            + "인사나 일상 대화처럼 기억일이 필요 없으면 호출하지 않는다.")
    public String getMemoryDays(ToolContext toolContext) {
        Long personaId = (Long) toolContext.getContext().get(PERSONA_ID_KEY);
        String memoryDays = chatMemoryReader.read(personaId);
        return memoryDays.isBlank() ? NO_MEMORY : memoryDays;
    }
}
