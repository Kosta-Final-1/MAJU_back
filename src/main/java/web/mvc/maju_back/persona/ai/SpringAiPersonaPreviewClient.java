package web.mvc.maju_back.persona.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResult;

//spring ai로 llm을 호출해서 예시 채팅을 만든다
@Component
@RequiredArgsConstructor
public class SpringAiPersonaPreviewClient implements PersonaPreviewClient {

    private static final String NO_SETTING = "(설정 없음)";
    private static final String NO_ANALYSIS = "(분석 결과 없음)";
    private static final String NO_FEEDBACK = "(피드백 없음)";

    private final ChatClient chatClient;

    @Value("classpath:prompts/persona-preview/system.md")
    private Resource systemPrompt;

    @Value("classpath:prompts/persona-preview/user.md")
    private Resource userPrompt;

    @Override
    public PersonaPreviewResult generate(PersonaDraftResponse draft, KakaoAnalysisResult analysis, String feedback) {
        //카톡 분석 결과가 없으면 "(분석 결과 없음)"으로 채운다
        //분석 결과 중에서 '구체적인 말투(analysisSummary)와 자주 쓰는 표현(analysisExpression)만 뽑아서 ai에게 전달한다"
        String analysisSummary = summaryOf(analysis);
        String analysisExpressions = expressionsOf(analysis);

        return chatClient.prompt()
                .system(systemPrompt) //ai에게 보낼 역할과 규칙 (고정된 지시)
                .user(user -> user.text(userPrompt) //사용자가 입력한 설정은 user 쪽에만 넣는다
                        .param("persona_name", draft.name())
                        .param("user_call_name", draft.userCallName())
                        .param("relationship", draft.relationshipDescription())
                        .param("personality", valueOrDefault(draft.personalityDescription(), NO_SETTING))
                        .param("speech_style", valueOrDefault(draft.speechStyle(), NO_SETTING))
                        .param("background", valueOrDefault(draft.backgroundRules(), NO_SETTING))
                        .param("analysis_speech_style", analysisSummary)
                        .param("analysis_expressions", analysisExpressions)
                        .param("feedback", valueOrDefault(feedback, NO_FEEDBACK)))
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT) //응답 형식을 모델에 강제한다
                .call()
                .entity(PersonaPreviewResult.class); //응답을 PersonaPreviewResult 객체로 받는다
    }

    //말투 요약. 분석 결과가 없으면 "(분석 결과 없음)"
    private String summaryOf(KakaoAnalysisResult analysis) {
        if (analysis == null) {
            return NO_ANALYSIS;
        }
        return valueOrDefault(analysis.speechStyleSummary(), NO_ANALYSIS);
    }

    //자주 쓰는 표현을 한 줄로 만든다. 분석 결과가 없으면 "(분석 결과 없음)"
    private String expressionsOf(KakaoAnalysisResult analysis) {
        if (analysis == null || analysis.frequentExpressions() == null) {
            return NO_ANALYSIS;
        }
        return valueOrDefault(String.join(", ", analysis.frequentExpressions()), NO_ANALYSIS);
    }

    //값이 없거나 공백뿐이면 대신 쓸 글자를 돌려준다
    private String valueOrDefault(String value, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value;
    }
}
