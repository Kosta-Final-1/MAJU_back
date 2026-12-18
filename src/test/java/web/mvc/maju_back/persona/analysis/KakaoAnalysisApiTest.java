package web.mvc.maju_back.persona.analysis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.persona.analysis.ai.KakaoAnalysisClient;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 분석 스레드가 저장된 작업을 읽어야 해서 @Transactional을 쓰지 않고, 테스트마다 새 회원을 만든다
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-kakao-analysis",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "spring.ai.openai.api-key=test-key",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
class KakaoAnalysisApiTest {

    private static final KakaoAnalysisResult RESULT = new KakaoAnalysisResult(
            List.of("다정한"), List.of("반말"), "반말을 쓴다.", List.of("ㅎㅎ"));

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @MockitoBean // 실제 AI는 호출하지 않는다
    private KakaoAnalysisClient aiClient;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
    }

    @Test
    void listsSpeakers() throws Exception {
        mvc.perform(multipart("/api/analysis-jobs/speakers")
                        .file(chat(1))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + loginToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.speakers.length()").value(2))
                .andExpect(jsonPath("$.speakers[0].name").value("짱구"))
                .andExpect(jsonPath("$.speakers[1].name").value("철수"));
    }

    @Test
    void returnsKeywordsWhenAnalysisCompletes() throws Exception {
        when(aiClient.analyze(anyString(), any())).thenReturn(RESULT);
        String token = loginToken();

        long jobId = acceptedJobId(token);

        waitForStatus(token, jobId, "COMPLETED");
        getJob(token, jobId)
                .andExpect(jsonPath("$.result.personalityKeywords[0]").value("다정한"))
                .andExpect(jsonPath("$.result.speechStyleKeywords[0]").value("반말"));
    }

    @Test
    void marksJobFailedWhenAiFails() throws Exception {
        when(aiClient.analyze(anyString(), any())).thenThrow(new IllegalStateException("AI 오류"));
        String token = loginToken();

        waitForStatus(token, acceptedJobId(token), "FAILED");
    }

    @Test
    void marksJobFailedWhenAiReturnsNothing() throws Exception {
        when(aiClient.analyze(anyString(), any())).thenReturn(null);
        String token = loginToken();

        waitForStatus(token, acceptedJobId(token), "FAILED");
    }

    @Test
    void rejectsSecondRequestWhileAnalyzing() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        when(aiClient.analyze(anyString(), any())).thenAnswer(invocation -> {
            release.await(5, TimeUnit.SECONDS); // 첫 분석이 끝나지 않게 붙잡아 둔다
            return RESULT;
        });
        String token = loginToken();
        long jobId = acceptedJobId(token);

        requestAnalysis(token, 10, true)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ANALYSIS_IN_PROGRESS"));

        release.countDown();
        waitForStatus(token, jobId, "COMPLETED");
    }

    @Test
    void rejectsRequestWithoutConsent() throws Exception {
        requestAnalysis(loginToken(), 10, false)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CONSENT_REQUIRED"));
    }

    @Test
    void rejectsTooFewMessages() throws Exception {
        requestAnalysis(loginToken(), 9, true)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NOT_ENOUGH_MESSAGE"));
    }

    @Test
    void hidesOtherMembersJob() throws Exception {
        when(aiClient.analyze(anyString(), any())).thenReturn(RESULT);
        String owner = loginToken();
        long jobId = acceptedJobId(owner);

        getJob(loginToken(), jobId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("JOB_NOT_FOUND"));

        waitForStatus(owner, jobId, "COMPLETED");
    }

    @Test
    void rejectsRequestWithoutToken() throws Exception {
        mvc.perform(get("/api/analysis-jobs/1"))
                .andExpect(status().isUnauthorized());
    }

    //========================헬퍼 메서드==========================//

    // 짱구의 메시지 count개와 철수의 메시지 1개가 담긴 대화 파일
    private MockMultipartFile chat(int count) {
        String text = "[짱구] [오후 1:00] 안녕 ㅎㅎ\n".repeat(count) + "[철수] [오후 1:01] 안녕\n";
        return new MockMultipartFile("file", "chat.txt", "text/plain", text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private ResultActions requestAnalysis(String token, int count, boolean consent) throws Exception {
        return mvc.perform(multipart("/api/analysis-jobs")
                .file(chat(count))
                .param("speakerName", "짱구")
                .param("consentAgreed", String.valueOf(consent))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private long acceptedJobId(String token) throws Exception {
        String response = requestAnalysis(token, 10, true)
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        return JsonMapper.builder().build().readTree(response).path("jobId").asLong();
    }

    private ResultActions getJob(String token, long jobId) throws Exception {
        return mvc.perform(get("/api/analysis-jobs/" + jobId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    // 분석은 다른 스레드에서 돌기 때문에 상태가 바뀔 때까지 잠깐씩 다시 조회한다
    private void waitForStatus(String token, long jobId, String expected) throws Exception {
        for (int i = 0; i < 50; i++) {
            String response = getJob(token, jobId).andReturn().getResponse().getContentAsString();
            if (expected.equals(JsonMapper.builder().build().readTree(response).path("status").asText())) {
                return;
            }
            Thread.sleep(100);
        }
        fail("작업 " + jobId + "의 상태가 " + expected + "가 되지 않았습니다.");
    }

    private String loginToken() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"test1234","nickname":"tester"}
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
