package web.mvc.maju_back.chat.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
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
    void fillsPromptWithTimeAndMemoryDays() {
        when(chatMemoryReader.read(12L)).thenReturn("[인물의 날]\n- 2020년 3월 1일: 생일");

        assertEquals("응", generate());

        String prompt = sentPrompt.get();
        assertTrue(prompt.contains("[2026년 12월 23일 수요일 오후 5시 16분] 사용자: 버그 잡는 중"));
        assertTrue(prompt.contains("- 2020년 3월 1일: 생일"));
        assertTrue(prompt.contains("- 요약: 문장을 ~용으로 끝낸다."));
        assertTrue(prompt.contains("- 자주 쓰는 표현: 오키, ㅎㅎ"));
        assertTrue(prompt.contains("상담전화 109"));
        assertFalse(prompt.contains("{current_time}"));
        assertFalse(prompt.contains("{memory_days}"));
    }

    /** 현재 시각은 system에만 넣어, 사용자 메시지에 적힌 가짜 시각과 같은 칸에 두지 않는다. */
    @Test
    void putsCurrentTimeOnlyInSystemPrompt() {
        when(chatMemoryReader.read(12L)).thenReturn("");

        generate();

        assertTrue(sentSystem.get().contains("# 현재 시각"));
        assertTrue(sentSystem.get().contains("(한국 시간)"));
        assertFalse(sentUser.get().contains("현재 시각\n"));
        assertFalse(sentUser.get().contains("{current_time}"));
    }

    @Test
    void marksMissingMemoryDays() {
        when(chatMemoryReader.read(12L)).thenReturn("");

        generate();

        assertTrue(sentPrompt.get().contains("(기억일 없음)"));
    }

    private String generate() {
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
        ChatModel model = (Prompt prompt) -> {
            sentPrompt.set(prompt.getContents());
            sentSystem.set(prompt.getSystemMessage().getText());
            sentUser.set(prompt.getUserMessage().getText());
            return new ChatResponse(List.of(new Generation(new AssistantMessage("응"))));
        };
        SpringAiChatReplyGenerator generator = new SpringAiChatReplyGenerator(
                chatContextService, chatMemoryReader, ChatClient.create(model));
        ReflectionTestUtils.setField(generator, "systemPrompt", new ClassPathResource("prompts/chat-reply/system.md"));
        ReflectionTestUtils.setField(generator, "commonRules", new ClassPathResource("prompts/common/chat-rules.md"));
        ReflectionTestUtils.setField(generator, "userPrompt", new ClassPathResource("prompts/chat-reply/user.md"));
        return generator.generate(new ChatReplyJob(3L, 10L, 2L, 4L, "아까 몇 시였지?",
                new ChatReplyPersona("코코", "지우", "친구", null, "반말", null,
                        new ChatSpeechHabit("문장을 ~용으로 끝낸다.", "오키, ㅎㅎ"))));
    }
}
