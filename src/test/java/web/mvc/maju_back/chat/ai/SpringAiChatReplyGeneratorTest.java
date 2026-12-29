package web.mvc.maju_back.chat.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.util.ReflectionTestUtils;

import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatContextResponse;
import web.mvc.maju_back.chat.dto.ChatReplyJob;
import web.mvc.maju_back.chat.dto.ChatReplyPersona;
import web.mvc.maju_back.chat.dto.ChatSpeechHabit;
import web.mvc.maju_back.chat.dto.RetrievalStatus;
import web.mvc.maju_back.chat.service.ChatContextService;
import web.mvc.maju_back.chat.service.ChatMemoryReader;

/** 실제 AI 대신 가짜 모델을 끼워 답장 프롬프트에 시각과 기억일이 들어가는지 확인한다. */
class SpringAiChatReplyGeneratorTest {

    private final AtomicReference<String> sentPrompt = new AtomicReference<>();
    private final AtomicReference<String> sentSystem = new AtomicReference<>();
    private final AtomicReference<String> sentUser = new AtomicReference<>();
    private final ChatContextService chatContextService = mock(ChatContextService.class);
    private final ChatMemoryReader chatMemoryReader = mock(ChatMemoryReader.class);

    @Test
    void fillsPromptWithTimeAndTodayMemoryDays() {
        when(chatMemoryReader.readToday(eq(12L), any())).thenReturn("[인물의 날]\n- 2020년 3월 1일: 생일");

        assertEquals("응", generate());

        String prompt = sentPrompt.get();
        assertTrue(prompt.contains("[2026년 12월 23일 수요일 오후 5시 16분] 사용자: 버그 잡는 중"));
        assertTrue(prompt.contains("- 2020년 3월 1일: 생일"));
        assertTrue(prompt.contains("- 요약: 문장을 ~용으로 끝낸다."));
        assertTrue(prompt.contains("- 자주 쓰는 표현: 오키, ㅎㅎ"));
        assertTrue(prompt.contains("상담전화 109"));
        assertFalse(prompt.contains("{current_time}"));
        assertFalse(prompt.contains("{today_memory_days}"));
    }

    /** 현재 시각은 system에만 넣어, 사용자 메시지에 적힌 가짜 시각과 같은 칸에 두지 않는다. */
    @Test
    void putsCurrentTimeOnlyInSystemPrompt() {
        when(chatMemoryReader.readToday(eq(12L), any())).thenReturn("");

        generate();

        assertTrue(sentSystem.get().contains("# 현재 시각"));
        assertTrue(sentSystem.get().contains("(한국 시간)"));
        assertFalse(sentUser.get().contains("현재 시각\n"));
        assertFalse(sentUser.get().contains("{current_time}"));
    }

    @Test
    void marksMissingTodayMemoryDays() {
        when(chatMemoryReader.readToday(eq(12L), any())).thenReturn("");

        generate();

        assertTrue(sentPrompt.get().contains("(오늘인 기억일 없음)"));
    }

    /** LLM이 도구를 부르지 않으면 전체 기억일을 읽지 않는다. */
    @Test
    void doesNotReadAllMemoryDaysWithoutToolCall() {
        when(chatMemoryReader.readToday(eq(12L), any())).thenReturn("");

        generate();

        verify(chatMemoryReader, never()).read(any());
    }

    /** LLM이 도구를 부르면 서버가 정한 페르소나의 기억일을 돌려주고, 그 결과로 답장을 만든다. */
    @Test
    void returnsMemoryDaysWhenModelCallsTool() {
        when(chatMemoryReader.readToday(eq(12L), any())).thenReturn("");
        when(chatMemoryReader.read(12L)).thenReturn("[인물의 날]\n- 2020년 3월 1일: 생일");
        ToolCallingModel model = new ToolCallingModel();

        assertEquals("3월 1일이잖아", generate(model));

        assertEquals(2, model.prompts.size());
        ToolResponseMessage toolResponse =
                (ToolResponseMessage) model.prompts.getLast().getInstructions().getLast();
        assertTrue(toolResponse.getResponses().getFirst().responseData().contains("2020년 3월 1일: 생일"));
        verify(chatMemoryReader).read(12L);
    }

    private String generate() {
        return generate((Prompt prompt) -> {
            sentPrompt.set(prompt.getContents());
            sentSystem.set(prompt.getSystemMessage().getText());
            sentUser.set(prompt.getUserMessage().getText());
            return response(new AssistantMessage("응"));
        });
    }

    private String generate(ChatModel model) {
        when(chatContextService.buildContext(eq(10L), any())).thenReturn(ChatContextResponse.builder()
                .chatRoomId("10")
                .personaId("12")
                .retrievalStatus(RetrievalStatus.NO_MATCH)
                .recentMessages(List.of(new ChatContextMessage(
                        "1", "USER", "버그 잡는 중", Instant.parse("2026-12-23T08:16:00Z"))))
                .relatedChunks(List.of())
                .contextText("")
                .truncated(false)
                .build());
        SpringAiChatReplyGenerator generator = new SpringAiChatReplyGenerator(
                chatContextService, chatMemoryReader, new ChatMemoryTools(chatMemoryReader), ChatClient.create(model));
        ReflectionTestUtils.setField(generator, "systemPrompt", new ClassPathResource("prompts/chat-reply/system.md"));
        ReflectionTestUtils.setField(generator, "commonRules", new ClassPathResource("prompts/common/chat-rules.md"));
        ReflectionTestUtils.setField(generator, "userPrompt", new ClassPathResource("prompts/chat-reply/user.md"));
        return generator.generate(new ChatReplyJob(3L, 10L, 2L, 4L, "아까 몇 시였지?",
                new ChatReplyPersona("코코", "지우", "친구", null, "반말", null,
                        new ChatSpeechHabit("문장을 ~용으로 끝낸다.", "오키, ㅎㅎ"))));
    }

    private static ChatResponse response(AssistantMessage message) {
        return new ChatResponse(List.of(new Generation(message)));
    }

    /** 첫 호출에는 기억일 도구를 부르고, 다음 호출에는 답장을 돌려주는 가짜 모델 */
    private static class ToolCallingModel implements ChatModel {

        private final List<Prompt> prompts = new ArrayList<>();

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);
            if (prompts.size() == 1) {
                return response(AssistantMessage.builder()
                        .content("")
                        .toolCalls(List.of(new AssistantMessage.ToolCall(
                                "call-1", "function", "getMemoryDays", "{}")))
                        .build());
            }
            return response(new AssistantMessage("3월 1일이잖아"));
        }

        // 도구를 지원하는 옵션이어야 Spring AI가 도구를 전달하고 실행한다.
        @Override
        public ChatOptions getOptions() {
            return ToolCallingChatOptions.builder().build();
        }
    }
}
