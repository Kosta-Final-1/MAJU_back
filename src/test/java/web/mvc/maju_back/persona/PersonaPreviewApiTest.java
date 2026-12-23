package web.mvc.maju_back.persona;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.repository.KakaoAnalysisJobRepository;
import web.mvc.maju_back.persona.dto.PersonaPreviewResult;
import web.mvc.maju_back.persona.ai.PersonaPreviewClient;
import web.mvc.maju_back.persona.repository.PersonaRepository;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-persona-preview",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "spring.ai.openai.api-key=test-key",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
@web.mvc.maju_back.auth.MockSignupVerification
class PersonaPreviewApiTest {

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private PersonaRepository personaRepository;

    @Autowired
    private KakaoAnalysisJobRepository jobRepository;

    @MockitoBean // 실제 AI는 호출하지 않는다
    private PersonaPreviewClient previewClient;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        when(previewClient.generate(any(), any(), any()))
                .thenReturn(new PersonaPreviewResult(List.of("다정한", "부드러운"), List.of("반말"), "딸", "",
                        List.of("지우야 밥은 먹었어?", "난 방금 먹었어 ㅎㅎ")));
    }

    @Test
    void returnsMessagesAndKeywords() throws Exception {
        String token = loginToken();

        preview(token, createDraft(token), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0]").value("지우야 밥은 먹었어?"))
                .andExpect(jsonPath("$.personalityKeywords[0]").value("다정한"))
                .andExpect(jsonPath("$.speechStyleKeywords[0]").value("반말"));
    }

    @Test
    void acceptsCompletedAnalysisJob() throws Exception {
        String token = loginToken();
        long personaId = createDraft(token);
        KakaoAnalysisJob job = createJob(personaId);
        job.complete(new KakaoAnalysisResult(List.of(), List.of(), "반말을 쓴다.", List.of()));

        preview(token, personaId, "{\"analysisJobId\":" + job.getId() + "}")
                .andExpect(status().isOk());
    }

    @Test
    void rejectsUnfinishedAnalysisJob() throws Exception {
        String token = loginToken();
        long personaId = createDraft(token);

        preview(token, personaId, "{\"analysisJobId\":" + createJob(personaId).getId() + "}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ANALYSIS_NOT_COMPLETED"));
    }

    @Test
    void hidesOtherMembersAnalysisJob() throws Exception {
        String token = loginToken();
        long otherPersonaId = createDraft(loginToken());

        preview(token, createDraft(token), "{\"analysisJobId\":" + createJob(otherPersonaId).getId() + "}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("JOB_NOT_FOUND"));
    }

    @Test
    void hidesOtherMembersDraft() throws Exception {
        long personaId = createDraft(loginToken());

        preview(loginToken(), personaId, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_DRAFT_NOT_FOUND"));
    }

    @Test
    void rejectsActivatedPersona() throws Exception {
        String token = loginToken();
        long personaId = createDraft(token);
        mvc.perform(post("/api/personas/drafts/" + personaId + "/activate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        preview(token, personaId, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_DRAFT_NOT_FOUND"));
    }

    @Test
    void returnsServiceUnavailableWhenAiFails() throws Exception {
        when(previewClient.generate(any(), any(), any())).thenThrow(new IllegalStateException("AI 오류"));
        String token = loginToken();

        preview(token, createDraft(token), null)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PREVIEW_GENERATION_FAILED"));
    }

    @Test
    void savesKeywordsWhenFeedbackGiven() throws Exception {
        String token = loginToken();
        long personaId = createDraft(token);

        preview(token, personaId, "{\"feedback\":\"부드럽게 말하고 딸이라고 불러\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personalityKeywords[1]").value("부드러운"));

        mvc.perform(get("/api/personas/drafts/" + personaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personalityDescription").value("다정한,부드러운"))
                .andExpect(jsonPath("$.userCallName").value("딸"))
                .andExpect(jsonPath("$.speechStyle").value("반말"));
    }

    @Test
    void rejectsTooLongFeedback() throws Exception {
        String token = loginToken();

        preview(token, createDraft(token), "{\"feedback\":\"" + "가".repeat(1001) + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void rejectsInvalidRequest() throws Exception {
        String token = loginToken();

        preview(token, createDraft(token), "{\"analysisJobId\":\"abc\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void rejectsRequestWithoutToken() throws Exception {
        mvc.perform(post("/api/personas/drafts/1/preview"))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions preview(String token, long personaId, String body) throws Exception {
        var request = post("/api/personas/drafts/" + personaId + "/preview")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mvc.perform(request);
    }

    /** 초안 주인의 분석 작업을 만든다. 처음 상태는 PENDING이다. */
    private KakaoAnalysisJob createJob(long personaId) {
        return jobRepository.save(KakaoAnalysisJob.create(
                personaRepository.findById(personaId).orElseThrow().getMember(), "코코"));
    }

    private long createDraft(String token) throws Exception {
        String response = mvc.perform(post("/api/personas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"코코","userCallName":"지우","relationshipDescription":"친구",
                                 "personalityDescription":"다정한","speechStyle":"반말"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonMapper.builder().build().readTree(response).path("personaId").asLong();
    }

    private String loginToken() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"test1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"tester"}
                                """.formatted(email)))
                .andExpect(status().isCreated());

        String login = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"%s","password":"test1234"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        return JsonMapper.builder().build().readTree(login).path("accessToken").asText();
    }
}
