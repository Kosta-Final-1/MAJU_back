package web.mvc.maju_back.persona.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResult;
import web.mvc.maju_back.persona.ai.SpringAiPersonaPreviewClient;

/** 실제 AI 대신 가짜 모델을 끼워 프롬프트 파일의 변수가 모두 채워지는지 확인한다. */
class SpringAiPersonaPreviewClientTest {

    private final AtomicReference<String> sentPrompt = new AtomicReference<>();

    @Test
    void fillsPromptWithDraftAndAnalysis() {
        PersonaPreviewResult result = client().generate(draft("다정한"),
                new KakaoAnalysisResult(List.of(), List.of(), "~라구윧으로 끝낸다.", List.of("히훗", "라구윧")), "더 짧게 말해");

        assertEquals(List.of("안녕"), result.messages());
        String prompt = sentPrompt.get();
        assertTrue(prompt.contains("사용자를 부르는 호칭: 지우"));
        assertTrue(prompt.contains("성격: 다정한"));
        assertTrue(prompt.contains("~라구윧으로 끝낸다."));
        assertTrue(prompt.contains("히훗, 라구윧"));
        assertTrue(prompt.contains("배경 설정: (설정 없음)"));
        assertTrue(prompt.contains("더 짧게 말해"));
    }

    /** AI가 설정을 먼저 정하고 채팅을 쓰려면, 응답 형식에서 messages가 맨 뒤여야 한다. */
    @Test
    void asksForSettingsBeforeMessages() {
        client().generate(draft("다정한"), null, null);

        String prompt = sentPrompt.get();
        int messages = prompt.lastIndexOf("\"messages\"");
        for (String setting : List.of("personalityKeywords", "speechStyleKeywords", "userCallName",
                "backgroundToAdd")) {
            int position = prompt.lastIndexOf("\"" + setting + "\"");
            assertTrue(position >= 0 && position < messages, setting);
        }
    }

    @Test
    void marksMissingValues() {
        client().generate(draft(null), null, null);

        assertTrue(sentPrompt.get().contains("성격: (설정 없음)"));
        assertTrue(sentPrompt.get().contains("요약: (분석 결과 없음)"));
        assertTrue(sentPrompt.get().contains("(피드백 없음)"));
    }

    private SpringAiPersonaPreviewClient client() {
        ChatModel model = (Prompt prompt) -> {
            sentPrompt.set(prompt.getContents());
            return new ChatResponse(List.of(new Generation(new AssistantMessage("{\"messages\":[\"안녕\"]}"))));
        };
        SpringAiPersonaPreviewClient client = new SpringAiPersonaPreviewClient(ChatClient.create(model));
        ReflectionTestUtils.setField(client, "systemPrompt",
                new ClassPathResource("prompts/persona-preview/system.md"));
        ReflectionTestUtils.setField(client, "userPrompt",
                new ClassPathResource("prompts/persona-preview/user.md"));
        return client;
    }

    private PersonaDraftResponse draft(String personality) {
        return new PersonaDraftResponse(1L, PersonaStatus.DRAFT, "코코", "지우", "친구",
                personality, "반말", null, Instant.now(), null);
    }
}
