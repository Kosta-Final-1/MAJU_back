package web.mvc.maju_back.persona;

import static org.hamcrest.Matchers.endsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-persona-read",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
@web.mvc.maju_back.auth.MockSignupVerification
class PersonaReadApiTest {

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
    }

    @Test
    void listsOwnPersonasByRecentUpdate() throws Exception {
        String token = loginToken("owner@example.com");
        createActivePersona(token, "하루");
        createActivePersona(token, "레이");

        // 수정 시각이 같아도 ID 내림차순 보조 정렬 때문에 나중에 만든 페르소나가 앞에 온다
        getWithToken("/api/personas", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("레이"))
                .andExpect(jsonPath("$[1].name").value("하루"))
                .andExpect(jsonPath("$[0].relationshipDescription").value("연인"))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[0].updatedAt").value(endsWith("+09:00")));
    }

    @Test
    void excludesDraftFromList() throws Exception {
        String token = loginToken("owner@example.com");
        createDraft(token, "하루");
        createActivePersona(token, "레이");

        // 만드는 중인 초안은 /drafts가 맡으므로 목록에는 완성된 페르소나만 나온다
        getWithToken("/api/personas", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("레이"));
    }

    @Test
    void returnsEmptyListWhenMemberHasNoPersona() throws Exception {
        getWithToken("/api/personas", loginToken("owner@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void excludesDeletedPersonaFromList() throws Exception {
        String token = loginToken("owner@example.com");
        long deletedId = createActivePersona(token, "하루");
        createActivePersona(token, "레이");
        // 삭제 API가 아직 없으므로 DB에 직접 삭제 시각을 기록하고, JPA가 기억하던 예전 값을 비운다
        entityManager.flush();
        jdbc.update("update personas set deleted_at = current_timestamp where id = ?", deletedId);
        entityManager.clear();

        getWithToken("/api/personas", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("레이"));
    }

    @Test
    void excludesOtherMembersPersonaFromList() throws Exception {
        createActivePersona(loginToken("owner@example.com"), "하루");

        getWithToken("/api/personas", loginToken("other@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void countsOnlyOwnNonDraftAndNonDeletedPersonas() throws Exception {
        String token = loginToken("owner@example.com");
        getWithToken("/api/personas/count", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));

        createDraft(token, "초안");
        long deletedId = createActivePersona(token, "삭제");
        createActivePersona(token, "레이");
        createActivePersona(loginToken("other@example.com"), "하루");
        entityManager.flush();
        jdbc.update("update personas set deleted_at = current_timestamp where id = ?", deletedId);
        entityManager.clear();

        getWithToken("/api/personas/count", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        mvc.perform(get("/api/personas/count")).andExpect(status().isUnauthorized());
    }

    @Test
    void returnsAllSettingsOfOwnPersona() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createActivePersona(token, "하루");

        getWithToken("/api/personas/" + id, token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personaId").value(id))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.name").value("하루"))
                .andExpect(jsonPath("$.userCallName").value("자기"))
                .andExpect(jsonPath("$.relationshipDescription").value("연인"))
                .andExpect(jsonPath("$.personalityDescription").value("다정한"))
                .andExpect(jsonPath("$.speechStyle").value("반말"))
                .andExpect(jsonPath("$.createdAt").value(endsWith("+09:00")))
                .andExpect(jsonPath("$.updatedAt").value(endsWith("+09:00")));
    }

    @Test
    void returnsNotFoundForDraft() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createDraft(token, "하루");

        // 초안 설정은 /drafts/{personaId}에서 보므로 상세 조회에서는 없는 것처럼 답한다
        getWithToken("/api/personas/" + id, token)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_NOT_FOUND"));
    }

    @Test
    void createdLocationPointsToDraftDetail() throws Exception {
        String token = loginToken("owner@example.com");
        MockHttpServletResponse created = mvc.perform(post("/api/personas")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"하루","userCallName":"자기","relationshipDescription":"연인"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse();
        long id = JsonMapper.builder().build().readTree(created.getContentAsString()).path("personaId").asLong();
        String location = created.getHeader(HttpHeaders.LOCATION);

        // 새로 만든 페르소나는 DRAFT라서, 서버가 알려 준 주소는 초안 상세 조회여야 바로 열린다
        assertEquals("/api/personas/drafts/" + id, location);
        getWithToken(location, token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personaId").value(id))
                .andExpect(jsonPath("$.name").value("하루"));
    }

    @Test
    void returnsNotFoundForMissingPersona() throws Exception {
        getWithToken("/api/personas/999999", loginToken("owner@example.com"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_NOT_FOUND"));
    }

    @Test
    void hidesOtherMembersPersonaAsNotFound() throws Exception {
        long id = createActivePersona(loginToken("owner@example.com"), "하루");

        getWithToken("/api/personas/" + id, loginToken("other@example.com"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_NOT_FOUND"));
    }

    @Test
    void returnsNotFoundForDeletedPersona() throws Exception {
        String token = loginToken("owner@example.com");
        long id = createActivePersona(token, "하루");
        entityManager.flush();
        jdbc.update("update personas set deleted_at = current_timestamp where id = ?", id);
        entityManager.clear();

        getWithToken("/api/personas/" + id, token)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_NOT_FOUND"));
    }

    @Test
    void rejectsNonNumericPersonaId() throws Exception {
        getWithToken("/api/personas/abc", loginToken("owner@example.com"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void rejectsReadRequestsWithoutToken() throws Exception {
        mvc.perform(get("/api/personas"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/personas/1"))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions getWithToken(String url, String token) throws Exception {
        return mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    /** 목록·상세 조회는 완성된 페르소나만 보여 줘서, 생성 후 활성화까지 거친다. */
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
