package web.mvc.maju_back.persona;

import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-persona-update-delete",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
@web.mvc.maju_back.auth.MockSignupVerification
class PersonaUpdateDeleteApiTest {

    private static final int NAME_MAX_LENGTH = 30;

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
    }

    @Test
    void updatesOnlyGivenFields() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createActivePersona(token, "하루");

        // 말투만 보냈으니 말투만 바뀌고 나머지는 만들 때 값 그대로여야 한다
        patchWithToken("/api/personas/" + id, token, """
                {"speechStyle":"존댓말"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personaId").value(id))
                .andExpect(jsonPath("$.speechStyle").value("존댓말"))
                .andExpect(jsonPath("$.name").value("하루"))
                .andExpect(jsonPath("$.userCallName").value("자기"))
                .andExpect(jsonPath("$.personalityDescription").value("다정한"))
                .andExpect(jsonPath("$.updatedAt").value(endsWith("+09:00")));

        // 응답만이 아니라 실제로 저장됐는지 상세 조회로 한 번 더 본다
        getWithToken("/api/personas/" + id, token)
                .andExpect(jsonPath("$.speechStyle").value("존댓말"))
                .andExpect(jsonPath("$.name").value("하루"));
    }

    @Test
    void movesUpdatedPersonaToFrontOfList() throws Exception {
        String token = loginToken("owner@example.com");
        long firstId = createActivePersona(token, "하루");
        createActivePersona(token, "레이");

        getWithToken("/api/personas", token)
                .andExpect(jsonPath("$[0].name").value("레이"));

        patchWithToken("/api/personas/" + firstId, token, """
                {"personalityDescription":"장난스러운"}
                """)
                .andExpect(status().isOk());

        // 상세정보만 고쳐도 수정 시각이 바뀌어서, 방금 고친 페르소나가 목록 맨 앞으로 온다
        getWithToken("/api/personas", token)
                .andExpect(jsonPath("$[0].name").value("하루"))
                .andExpect(jsonPath("$[1].name").value("레이"));
    }

    @Test
    void rejectsBlankName() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createActivePersona(token, "하루");

        // 이름은 꼭 있어야 해서 빈 값과 공백만 있는 값은 막는다
        patchWithToken("/api/personas/" + id, token, """
                {"name":""}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        patchWithToken("/api/personas/" + id, token, """
                {"name":"   "}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void rejectsUnicodeOnlyWhitespaceInRequiredFields() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createActivePersona(token, "하루");

        // 전각 공백(U+3000)과 넓은 공백(U+2003)도 눈에는 빈칸이라, 필수 항목 세 개 모두에서 막아야 한다
        for (String field : new String[] {"name", "userCallName", "relationshipDescription"}) {
            for (String blank : new String[] {"\\u3000", "\\u2003"}) {
                patchWithToken("/api/personas/" + id, token, """
                        {"%s":"%s"}
                        """.formatted(field, blank))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
            }
        }

        // 막힌 요청은 저장되지 않아서 이름이 그대로여야 한다
        getWithToken("/api/personas/" + id, token)
                .andExpect(jsonPath("$.name").value("하루"));
    }

    @Test
    void acceptsNameUpToMaxLengthAndRejectsLonger() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createActivePersona(token, "하루");

        patchWithToken("/api/personas/" + id, token, nameBody("가".repeat(NAME_MAX_LENGTH)))
                .andExpect(status().isOk());
        patchWithToken("/api/personas/" + id, token, nameBody("가".repeat(NAME_MAX_LENGTH + 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void clearsPersonalityWithEmptyString() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createActivePersona(token, "하루");

        // 성격은 비워 둘 수 있는 항목이라 빈 값을 보내면 비운다
        patchWithToken("/api/personas/" + id, token, """
                {"personalityDescription":""}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personalityDescription").value(""))
                .andExpect(jsonPath("$.name").value("하루"));
    }

    @Test
    void returnsNotFoundWhenUpdatingDraft() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createDraft(token, "하루");

        // 초안은 초안 수정 API(/drafts/{personaId})가 맡아서 여기서는 없는 것처럼 답한다
        patchWithToken("/api/personas/" + id, token, nameBody("레이"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_NOT_FOUND"));
    }

    @Test
    void hidesOtherMembersPersonaWhenUpdating() throws Exception {
        String ownerToken = loginToken("owner@example.com");
        long id = createActivePersona(ownerToken, "하루");

        patchWithToken("/api/personas/" + id, loginToken("other@example.com"), nameBody("레이"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_NOT_FOUND"));

        // 남이 보낸 수정은 반영되지 않아야 한다
        getWithToken("/api/personas/" + id, ownerToken)
                .andExpect(jsonPath("$.name").value("하루"));
    }

    @Test
    void rejectsNonNumericPersonaIdWhenUpdating() throws Exception {
        patchWithToken("/api/personas/abc", loginToken("owner@example.com"), nameBody("레이"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void deletesOwnPersona() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createActivePersona(token, "하루");

        // 지운 뒤에는 보여 줄 내용이 없어서 본문 없이 204로 답한다
        deleteWithToken("/api/personas/" + id, token)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    void deletedPersonaDisappearsFromReads() throws Exception {
        String token = loginToken("owner@example.com");
        long deletedId = createActivePersona(token, "하루");
        createActivePersona(token, "레이");

        deleteWithToken("/api/personas/" + deletedId, token)
                .andExpect(status().isNoContent());

        // 행은 남아 있지만 조회는 지운 시각이 없는 것만 가져와서 목록·상세 모두에서 사라진다
        getWithToken("/api/personas/" + deletedId, token)
                .andExpect(status().isNotFound());
        getWithToken("/api/personas", token)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("레이"));
    }

    @Test
    void returnsNotFoundWhenDeletingTwice() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createActivePersona(token, "하루");

        deleteWithToken("/api/personas/" + id, token)
                .andExpect(status().isNoContent());
        deleteWithToken("/api/personas/" + id, token)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_NOT_FOUND"));
    }

    @Test
    void returnsNotFoundWhenDeletingDraft() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createDraft(token, "하루");

        deleteWithToken("/api/personas/" + id, token)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_NOT_FOUND"));
    }

    @Test
    void hidesOtherMembersPersonaWhenDeleting() throws Exception {
        String ownerToken = loginToken("owner@example.com");
        long id = createActivePersona(ownerToken, "하루");

        deleteWithToken("/api/personas/" + id, loginToken("other@example.com"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_NOT_FOUND"));

        // 남이 보낸 삭제는 반영되지 않아서 주인은 계속 볼 수 있어야 한다
        getWithToken("/api/personas/" + id, ownerToken)
                .andExpect(status().isOk());
    }

    @Test
    void rejectsUpdateAndDeleteWithoutToken() throws Exception {
        mvc.perform(patch("/api/personas/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nameBody("레이")))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/personas/1"))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions getWithToken(String url, String token) throws Exception {
        return mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions patchWithToken(String url, String token, String body) throws Exception {
        return mvc.perform(patch(url)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions deleteWithToken(String url, String token) throws Exception {
        return mvc.perform(delete(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private String nameBody(String name) {
        return """
                {"name":"%s"}
                """.formatted(name);
    }

    /** 수정·삭제는 완성된 페르소나만 받아서, 생성 후 활성화까지 거친다. */
    private long createActivePersona(String token, String name) throws Exception {
        long id = createDraft(token, name);
        mvc.perform(post("/api/personas/drafts/" + id + "/activate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        return id;
    }

    /** 실제 생성 API를 거쳐 DRAFT 페르소나를 만들고 응답의 ID를 꺼낸다. */
    private long createDraft(String token, String name) throws Exception {
        String response = mvc.perform(post("/api/personas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","userCallName":"자기","relationshipDescription":"연인",
                                 "personalityDescription":"다정한","speechStyle":"반말"}
                                """.formatted(name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonMapper.builder().build().readTree(response).path("personaId").asLong();
    }

    /** 남의 페르소나 접근을 확인하려면 회원이 둘 필요해서 이메일을 받아 가입과 로그인을 한다. */
    private String loginToken(String email) throws Exception {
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
