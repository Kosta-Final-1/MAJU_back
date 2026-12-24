package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatMessageText;
import web.mvc.maju_back.persona.domain.PersonaInfo;

/**
 * 후보를 만들 때 AI에 넘길 값입니다. AI 호출은 트랜잭션 밖에서 하므로 엔티티 대신 값만 담습니다.
 * currentReply는 원본이 아니라 지금 화면에 보이는 답변(선택된 후보가 있으면 그 내용)입니다.
 */
public record ChatCandidateTarget(
        Long questionMessageId,
        String question,
        String currentReply,
        String personaName,
        String userCallName,
        String relationship,
        String personality,
        String speechStyle,
        String backgroundRules,
        ChatSpeechHabit speechHabit
) {
    public static ChatCandidateTarget of(ChatMessage question, String currentReply, PersonaInfo persona) {
        return new ChatCandidateTarget(
                question.getId(),
                ChatMessageText.forQuestion(question),
                currentReply,
                persona.getName(),
                persona.getUserCallName(),
                persona.getRelationshipDescription(),
                persona.getPersonalityDescription(),
                persona.getSpeechStyle(),
                persona.getBackgroundRules(),
                ChatSpeechHabit.from(persona));
    }
}
