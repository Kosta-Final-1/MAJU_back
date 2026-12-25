package web.mvc.maju_back.notification.ai;

import java.util.Optional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/** Spring AI로 LLM을 불러 알림 문구를 페르소나 말투로 다시 쓴다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class SpringAiPushTextWriter implements PushTextWriter {

    private static final String NO_SETTING = "(설정 없음)";
    private static final String NO_ANALYSIS = "(분석 결과 없음)";

    private final ChatClient chatClient;

    @Value("classpath:prompts/anniversary-push/system.md")
    private Resource systemPrompt;

    @Value("classpath:prompts/anniversary-push/user.md")
    private Resource userPrompt;

    @Override
    public Optional<String> write(PushTextRequest request) {
        // AI가 실패해도 알림은 고정 문구로 나가야 해서, 예외를 여기서 끝내고 빈 값을 돌려준다.
        try {
            PushTextResult result = call(request);
            return PushTextPolicy.accept(result == null ? null : result.message());
        } catch (RuntimeException exception) {
            // 프롬프트와 문구에는 개인 설정이 들어 있어서 로그에는 ID와 예외 종류만 남긴다.
            log.warn("알림 문구 AI 생성 실패 personaId={} error={}",
                    request.personaId(), exception.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    // 사용자가 입력한 설정은 user 쪽 칸에만 넣는다. 규칙은 system에만 둔다.
    private PushTextResult call(PushTextRequest request) {
        return chatClient.prompt()
                .system(systemPrompt)
                .user(user -> user.text(userPrompt)
                        .param("persona_name", valueOrDefault(request.personaName(), NO_SETTING))
                        .param("user_call_name", valueOrDefault(request.userCallName(), NO_SETTING))
                        .param("relationship", valueOrDefault(request.relationship(), NO_SETTING))
                        .param("personality", valueOrDefault(request.personality(), NO_SETTING))
                        .param("speech_style", valueOrDefault(request.speechStyle(), NO_SETTING))
                        .param("analysis_speech_style", valueOrDefault(request.analysisSpeechStyle(), NO_ANALYSIS))
                        .param("analysis_expressions", valueOrDefault(request.analysisExpressions(), NO_ANALYSIS))
                        .param("occasion", valueOrDefault(request.occasion(), NO_SETTING))
                        .param("slot", valueOrDefault(request.slot(), NO_SETTING))
                        .param("base_text", valueOrDefault(request.baseText(), NO_SETTING)))
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT)
                .call()
                .entity(PushTextResult.class);
    }

    // 값이 없거나 공백뿐이면 프롬프트에 null 대신 넣을 글자를 돌려준다.
    private String valueOrDefault(String value, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value;
    }
}
