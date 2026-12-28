package web.mvc.maju_back.persona.analysis;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.persona.analysis.ai.KakaoAnalysisClient;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 맥북에서 내보낸 csv 파일도 txt와 같은 API로 올릴 수 있는지 확인한다 (분석 스레드가 작업을 읽어서 @Transactional은 쓰지 않음)
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-kakao-csv-upload",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "spring.ai.openai.api-key=test-key",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@web.mvc.maju_back.auth.MockSignupVerification
class KakaoCsvUploadApiTest {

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
    void csv_파일의_화자_목록을_돌려준다() throws Exception {
        mvc.perform(multipart("/api/analysis-jobs/speakers")
                        .file(chatCsv(1))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + loginToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.speakers.length()").value(2))
                .andExpect(jsonPath("$.speakers[0].name").value("민수"))
                .andExpect(jsonPath("$.speakers[1].name").value("철수"));
    }

    @Test
    void csv_파일로_분석을_요청하면_선택한_화자의_메시지만_AI에게_전달한다() throws Exception {
        when(aiClient.analyze(anyString(), any())).thenReturn(RESULT);
        String token = loginToken();

        String response = mvc.perform(multipart("/api/analysis-jobs")
                        .file(chatCsv(10))
                        .param("speakerName", "민수")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        long jobId = JsonMapper.builder().build().readTree(response).path("jobId").asLong();

        // 철수의 메시지와 입장 안내는 빠지고, 민수의 메시지 10개만 넘어간다
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<KakaoMessage>> messages = ArgumentCaptor.forClass(List.class);
        verify(aiClient, timeout(5000)).analyze(eq("민수"), messages.capture());
        assertEquals(10, messages.getValue().size());

        waitForCompleted(token, jobId);
    }

    @Test
    void 메시지가_500개를_넘어도_모두_AI에게_전달한다() throws Exception {
        when(aiClient.analyze(anyString(), any())).thenReturn(RESULT);
        String token = loginToken();

        String response = mvc.perform(multipart("/api/analysis-jobs")
                        .file(chatCsv(600))
                        .param("speakerName", "민수")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        long jobId = JsonMapper.builder().build().readTree(response).path("jobId").asLong();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<KakaoMessage>> messages = ArgumentCaptor.forClass(List.class);
        verify(aiClient, timeout(5000)).analyze(eq("민수"), messages.capture());
        assertEquals(600, messages.getValue().size());

        waitForCompleted(token, jobId);
    }

    @Test
    void 따옴표가_깨진_csv_파일은_422로_답한다() throws Exception {
        String broken = "Date,User,Message\n2026-11-16 17:50:58,\"민수\",\"닫히지 않은 따옴표\n";

        mvc.perform(multipart("/api/analysis-jobs/speakers")
                        .file(new MockMultipartFile("file", "chat.csv", "text/csv",
                                broken.getBytes(StandardCharsets.UTF_8)))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + loginToken()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("NO_MESSAGES"));
    }

    //========================헬퍼 메서드==========================//

    // 입장 안내 1줄, 민수의 메시지 count개, 철수의 메시지 1개가 담긴 맥북 형식(csv) 대화 파일
    private MockMultipartFile chatCsv(int count) {
        String csv = "Date,User,Message\n"
                + "2026-11-16 17:50:23,\"철수\",\"철수님이 들어왔습니다.\n타인, 기관 등의 사칭에 유의해 주세요.\"\n"
                + "2026-11-16 17:51:00,\"민수\",\"안녕 ㅎㅎ\"\n".repeat(count)
                + "2026-11-16 17:52:00,\"철수\",\"안녕\"\n";
        return new MockMultipartFile("file", "chat.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
    }

    // 분석은 다른 스레드에서 돌기 때문에 완료될 때까지 잠깐씩 다시 조회한다
    private void waitForCompleted(String token, long jobId) throws Exception {
        for (int i = 0; i < 50; i++) {
            String response = mvc.perform(get("/api/analysis-jobs/" + jobId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andReturn().getResponse().getContentAsString();
            if ("COMPLETED".equals(JsonMapper.builder().build().readTree(response).path("status").asText())) {
                return;
            }
            Thread.sleep(100);
        }
        fail("작업 " + jobId + "이 완료되지 않았습니다.");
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
