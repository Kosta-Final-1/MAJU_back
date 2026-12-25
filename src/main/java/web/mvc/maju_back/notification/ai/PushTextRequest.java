package web.mvc.maju_back.notification.ai;

/**
 * 알림 문구를 AI에게 부탁할 때 넘기는 값이다. prompts/anniversary-push/user.md의 칸과 하나씩 맞는다.
 * 날과 시간대는 "크리스마스", "아침"처럼 사람이 읽는 글자로 받는다. 이 부품이 알림 enum을 몰라도 되게 한다.
 * 비어 있는 값은 null이어도 된다. 프롬프트에 넣을 때 "(설정 없음)" 같은 글자로 바꾼다.
 */
public record PushTextRequest(
        Long personaId,
        String personaName,
        String userCallName,
        String relationship,
        String personality,
        String speechStyle,
        String analysisSpeechStyle,
        String analysisExpressions,
        String occasion,
        String slot,
        String baseText
) {
}
