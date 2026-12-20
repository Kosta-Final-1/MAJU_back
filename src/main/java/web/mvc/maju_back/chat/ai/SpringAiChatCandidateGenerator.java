package web.mvc.maju_back.chat.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.AdvisorParams;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import web.mvc.maju_back.chat.dto.ChatCandidateResult;
import web.mvc.maju_back.chat.dto.ChatCandidateTarget;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatContextResponse;

import java.util.List;

/** Spring AI로 LLM을 한 번 호출해 후보 여러 개를 한꺼번에 받습니다. 서로 다른 후보를 얻기 위해 나눠 호출하지 않습니다. */
@Component
@RequiredArgsConstructor
public class SpringAiChatCandidateGenerator implements ChatCandidateGenerator {

    private static final String NO_SETTING = "(설정 없음)";
    private static final String NO_CONTEXT = "(없음)";
    private static final String NO_FEEDBACK = "(의견 없음)";

    private final ChatClient chatClient;

    @Value("classpath:prompts/chat-candidate/system.md")
    private Resource systemPrompt;

    @Value("classpath:prompts/chat-candidate/user.md")
    private Resource userPrompt;

    @Override
    public ChatCandidateResult generate(
            ChatCandidateTarget target, ChatContextResponse context, int candidateCount, String feedback) {
        List<Message> recentMessages = context.recentMessages().stream()
                .map(this::toAiMessage)
                .toList();

        return chatClient.prompt()
                .system(systemPrompt)
                .messages(recentMessages)
                .user(user -> user.text(userPrompt)
                        .param("persona_name", target.personaName())
                        .param("user_call_name", target.userCallName())
                        .param("relationship", target.relationship())
                        .param("personality", valueOrDefault(target.personality(), NO_SETTING))
                        .param("speech_style", valueOrDefault(target.speechStyle(), NO_SETTING))
                        .param("background", valueOrDefault(target.backgroundRules(), NO_SETTING))
                        .param("related_context", valueOrDefault(context.contextText(), NO_CONTEXT))
                        .param("current_message", target.question())
                        .param("current_reply", target.currentReply())
                        .param("feedback", valueOrDefault(feedback, NO_FEEDBACK))
                        .param("candidate_count", candidateCount))
                .advisors(AdvisorParams.ENABLE_NATIVE_STRUCTURED_OUTPUT) // 응답 형식을 모델에 강제한다
                .call()
                .entity(ChatCandidateResult.class);
    }

    // 최근 대화는 실제 대화처럼 사용자 말과 AI 말로 나눠 전달한다.
    private Message toAiMessage(ChatContextMessage message) {
        return "PERSONA".equals(message.senderType())
                ? new AssistantMessage(message.content())
                : new UserMessage(message.content());
    }

    private String valueOrDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
