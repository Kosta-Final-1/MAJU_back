package web.mvc.maju_back.chat.ai;

import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import web.mvc.maju_back.chat.domain.ChatPromptTime;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatContextRequest;
import web.mvc.maju_back.chat.dto.ChatContextResponse;
import web.mvc.maju_back.chat.dto.ChatReplyJob;
import web.mvc.maju_back.chat.dto.ChatReplyPersona;
import web.mvc.maju_back.chat.service.ChatContextService;
import web.mvc.maju_back.chat.service.ChatMemoryReader;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

/**
 * M-01 문맥(최근 대화 + 관련 과거 대화)과 오늘의 기억일을 모은 뒤 Spring AI로 페르소나 답장을 만듭니다.
 * 나머지 기억일은 LLM이 필요할 때 ChatMemoryTools로 조회합니다.
 */
@Component
@RequiredArgsConstructor
public class SpringAiChatReplyGenerator implements ChatReplyGenerator {

    private static final String NO_SETTING = "(설정 없음)";
    private static final String NO_HISTORY = "(이전 대화 없음)";
    private static final String NO_RELATED = "(관련된 과거 대화 없음)";
    private static final String NO_ANALYSIS = "(분석 결과 없음)";
    private static final String NO_TODAY_MEMORY = "(오늘인 기억일 없음)";
    private static final String USER_LABEL = "사용자";

    private final ChatContextService chatContextService;
    private final ChatMemoryReader chatMemoryReader;
    private final ChatMemoryTools chatMemoryTools;
    private final ChatClient chatClient;

    @Value("classpath:prompts/chat-reply/system.md")
    private Resource systemPrompt;

    @Value("classpath:prompts/common/chat-rules.md")
    private Resource commonRules;

    @Value("classpath:prompts/chat-reply/user.md")
    private Resource userPrompt;

    @Override
    public String generate(ChatReplyJob job) {
        ChatContextResponse context = chatContextService.buildContext(job.roomId(), new ChatContextRequest(
                String.valueOf(job.memberId()), String.valueOf(job.questionMessageId()), job.question(), null));
        Long personaId = Long.valueOf(context.personaId());
        Instant now = Instant.now();
        String todayMemoryDays = chatMemoryReader.readToday(personaId, ChatPromptTime.toDate(now));
        ChatReplyPersona persona = job.persona();

        String reply = chatClient.prompt()
                .system(ChatPromptFiles.system(systemPrompt, commonRules, now))
                .user(user -> user.text(userPrompt)
                        .param("persona_name", persona.name())
                        .param("user_call_name", persona.userCallName())
                        .param("relationship", persona.relationship())
                        .param("personality", valueOrDefault(persona.personality(), NO_SETTING))
                        .param("speech_style", valueOrDefault(persona.speechStyle(), NO_SETTING))
                        .param("background", valueOrDefault(persona.background(), NO_SETTING))
                        .param("analysis_speech_style",
                                valueOrDefault(persona.speechHabit().summary(), NO_ANALYSIS))
                        .param("analysis_expressions",
                                valueOrDefault(persona.speechHabit().expressions(), NO_ANALYSIS))
                        .param("today_memory_days", valueOrDefault(todayMemoryDays, NO_TODAY_MEMORY))
                        .param("related_history", valueOrDefault(context.contextText(), NO_RELATED))
                        .param("recent_history", recentHistory(context.recentMessages(), persona.name()))
                        .param("question", job.question()))
                .tools(chatMemoryTools)
                .toolContext(ChatMemoryTools.contextOf(personaId))
                .call()
                .content();

        if (reply == null || reply.isBlank()) {
            throw new IllegalStateException("LLM 답장이 비어 있습니다.");
        }
        return reply.strip();
    }

    // 최근 대화를 "[보낸 시각] 이름: 내용" 줄로 이어 붙인다. 오래된 순서다.
    private String recentHistory(List<ChatContextMessage> messages, String personaName) {
        if (messages.isEmpty()) {
            return NO_HISTORY;
        }
        return messages.stream()
                .map(message -> timeLabel(message.createdAt())
                        + ("USER".equals(message.senderType()) ? USER_LABEL : personaName)
                        + ": " + message.content())
                .collect(Collectors.joining("\n"));
    }

    // 보낸 시각을 "[시각] "으로 만든다. 모르면 붙이지 않는다
    private String timeLabel(Instant createdAt) {
        return createdAt == null ? "" : "[" + ChatPromptTime.format(createdAt) + "] ";
    }

    // 값이 없거나 공백뿐이면 대신 쓸 글자를 돌려준다
    private String valueOrDefault(String value, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value;
    }
}
