package web.mvc.maju_back.chat.dto;

import java.util.List;

import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.domain.PersonaInfo;

/**
 * 카톡 분석에서 찾은 말버릇입니다. 답장과 답변 후보 프롬프트에 함께 씁니다.
 * 연결된 분석이 없거나 찾은 내용이 없으면 값이 null입니다.
 */
public record ChatSpeechHabit(
        String summary,
        String expressions
) {
    public static final ChatSpeechHabit NONE = new ChatSpeechHabit(null, null);

    /** 트랜잭션 안에서 페르소나에 연결된 분석 결과를 꺼내 담습니다. */
    public static ChatSpeechHabit from(PersonaInfo info) {
        KakaoAnalysisJob job = info.getKakaoAnalysisJob();
        if (job == null || job.getResultJson() == null) {
            return NONE;
        }
        KakaoAnalysisResult result = job.getResultJson();
        List<String> expressions = result.frequentExpressions();
        return new ChatSpeechHabit(
                result.speechStyleSummary(),
                expressions == null ? null : String.join(", ", expressions));
    }
}
