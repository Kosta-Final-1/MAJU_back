package web.mvc.maju_back.chat.dto;

import web.mvc.maju_back.persona.domain.PersonaInfo;

/** 답장 프롬프트에 넣을 페르소나 설정입니다. */
public record ChatReplyPersona(
        String name,
        String userCallName,
        String relationship,
        String personality,
        String speechStyle,
        String background,
        ChatSpeechHabit speechHabit
) {
    /** 트랜잭션 안에서 페르소나 설정 값을 꺼내 담습니다. */
    public static ChatReplyPersona from(PersonaInfo info) {
        return new ChatReplyPersona(
                info.getName(),
                info.getUserCallName(),
                info.getRelationshipDescription(),
                info.getPersonalityDescription(),
                info.getSpeechStyle(),
                info.getBackgroundRules(),
                ChatSpeechHabit.from(info));
    }
}
