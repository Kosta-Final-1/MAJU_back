package web.mvc.maju_back.persona;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.List;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;
import web.mvc.maju_back.persona.service.PersonaDraftCleanupScheduler;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-persona",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
@web.mvc.maju_back.auth.MockSignupVerification
class PersonaApiTest {

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private PersonaCategoryRepository personaCategoryRepository;

    @Autowired
    private PersonaDraftCleanupScheduler cleanupScheduler;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private MockMvc mvc;
    private Long relationshipCategoryId;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();

        // H2는 create-drop으로 빈 테이블만 만들어지므로 카테고리를 직접 넣는다
        relationshipCategoryId = personaCategoryRepository
                .save(new PersonaCategory("반려동물", "설명", PersonaCategoryStatus.RELATIONSHIP)).getId();
        personaCategoryRepository.save(new PersonaCategory("다정함", "설명", PersonaCategoryStatus.PERSONALITY));
        personaCategoryRepository.save(new PersonaCategory("반말", "설명", PersonaCategoryStatus.SPEECH));
    }

    @Test
    void returnsCategoriesGroupedByStatus() throws Exception {
        mvc.perform(get("/api/persona-categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + loginToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relationships.length()").value(1))
                .andExpect(jsonPath("$.relationships[0].categoryId").value(relationshipCategoryId))
                .andExpect(jsonPath("$.relationships[0].name").value("반려동물"))
                .andExpect(jsonPath("$.relationships[0].description").value("설명"))
                .andExpect(jsonPath("$.personalities.length()").value(1))
                .andExpect(jsonPath("$.personalities[0].name").value("다정함"))
                .andExpect(jsonPath("$.speechStyles.length()").value(1))
                .andExpect(jsonPath("$.speechStyles[0].name").value("반말"));
    }

    @Test
    void rejectsCategoryRequestWithoutToken() throws Exception {
        mvc.perform(get("/api/persona-categories"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createsDraftPersona() throws Exception {
        createPersona(loginToken(), """
                {"relationshipDescription":"친구,동료","name":"코코","userCallName":"주인"}
                """)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/api/personas/")))
                .andExpect(jsonPath("$.personaId").isNumber())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.createdAt").value(endsWith("+09:00")));
    }

    /** 이어쓰기부터 최종 활성화까지 같은 ID를 써서 새 초안이 생기지 않는 흐름을 검증합니다. */
    @Test
    void resumesAndActivatesTheSameDraft() throws Exception {
        String token = loginToken();
        long id = createDraft(token);
        String draftUrl = "/api/personas/drafts/" + id;
        entityManager.flush();
        entityManager.clear();

        mvc.perform(get("/api/personas/drafts").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].personaId").value(id));
        mvc.perform(get(draftUrl).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.relationshipDescription").value("친구,동료"))
                .andExpect(jsonPath("$.personalityDescription").value("다정함,호기심 많음"))
                .andExpect(jsonPath("$.speechStyle").value("반말,친근하게"))
                .andExpect(jsonPath("$.categoryId").doesNotHaveJsonPath());

        mvc.perform(patch(draftUrl).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"코코","userCallName":"주인","relationshipDescription":"가족,보호자",
                                 "personalityDescription":"차분함,다정함","speechStyle":"존댓말,정중하게"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personaId").value(id))
                .andExpect(jsonPath("$.relationshipDescription").value("가족,보호자"))
                .andExpect(jsonPath("$.personalityDescription").value("차분함,다정함"))
                .andExpect(jsonPath("$.speechStyle").value("존댓말,정중하게"));

        entityManager.clear();

        mvc.perform(post(draftUrl + "/activate").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personaId").value(id))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.relationshipDescription").value("가족,보호자"))
                .andExpect(jsonPath("$.personalityDescription").value("차분함,다정함"))
                .andExpect(jsonPath("$.speechStyle").value("존댓말,정중하게"));
        mvc.perform(get("/api/personas/drafts").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "9223372036854775808"})
    void rejectsMalformedDraftIdInEveryDraftAction(String id) throws Exception {
        String token = loginToken();
        String draftUrl = "/api/personas/drafts/" + id;
        var update = patch(draftUrl).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"코코","userCallName":"주인","relationshipDescription":"친구,동료"}
                """);

        for (var request : List.of(get(draftUrl), update, post(draftUrl + "/activate"))) {
            mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
    }

    /** 만료 초안과 상세정보만 삭제되고 미만료 초안과 활성 페르소나는 보존되는지 검증합니다. */
    @Test
    void cleanupDeletesOnlyExpiredDraftsAndTheirDetails() throws Exception {
        String token = loginToken();
        long expiredId = createDraft(token);
        long currentId = createDraft(token);
        long activeId = createDraft(token);
        mvc.perform(post("/api/personas/drafts/{id}/activate", activeId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        entityManager.flush();
        // 보관 기간만큼 기다리지 않고 만료 조건을 재현하고, 오래된 ACTIVE도 삭제되지 않는지 비교합니다.
        jdbc.update("update personas set updated_at = ? where id in (?, ?)",
                OffsetDateTime.now().minusDays(8), expiredId, activeId);
        entityManager.clear();
        Long expiredInfoId = jdbc.queryForObject(
                "select persona_info_id from personas where id = ?", Long.class, expiredId);

        mvc.perform(get("/api/personas/drafts/{id}", expiredId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERSONA_DRAFT_NOT_FOUND"));
        cleanupScheduler.deleteExpiredDrafts();
        entityManager.flush();

        assertEquals(0, jdbc.queryForObject("select count(*) from personas where id = ?", Integer.class, expiredId));
        assertEquals(0, jdbc.queryForObject("select count(*) from persona_info where id = ?", Integer.class, expiredInfoId));
        assertEquals(2, jdbc.queryForObject("select count(*) from personas where id in (?, ?)",
                Integer.class, currentId, activeId));
    }

    /** 활성화 전에 저장한 페르소나 기억은 조회되고, 초안이 만료되면 기억까지 함께 삭제됩니다. */
    @Test
    void savesMemoryForDraftAndCleanupDeletesIt() throws Exception {
        String token = loginToken();
        long draftId = createDraft(token);
        // 정확한 날짜와 대략적인 날짜는 서로 다른 테이블에 저장되므로 둘 다 확인한다
        for (String body : List.of(
                """
                {"title":"첫 만남","year":2020,"month":3,"day":1,"categories":["추억"]}""",
                """
                {"title":"여름 산책","year":2021,"season":"SUMMER"}""")) {
            mvc.perform(post("/api/memories/personas/{id}", draftId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isCreated());
        }
        entityManager.flush();
        entityManager.clear();
        mvc.perform(get("/api/memories/personas/{id}", draftId).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));

        jdbc.update("update personas set updated_at = ? where id = ?", OffsetDateTime.now().minusDays(8), draftId);
        entityManager.clear();
        cleanupScheduler.deleteExpiredDrafts();
        entityManager.flush();

        for (String table : List.of("personas", "exact_memory", "approx_memory", "memory_info", "memory_categories")) {
            assertEquals(0, jdbc.queryForObject("select count(*) from " + table, Integer.class), table);
        }
    }

    /** 만료됐지만 아직 정리되지 않은 초안에는 기억을 저장할 수 없습니다. */
    @Test
    void rejectsMemoryForExpiredDraft() throws Exception {
        String token = loginToken();
        long draftId = createDraft(token);
        jdbc.update("update personas set updated_at = ? where id = ?", OffsetDateTime.now().minusDays(8), draftId);
        entityManager.clear();

        mvc.perform(post("/api/memories/personas/{id}", draftId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"첫 만남","year":2020,"month":3,"day":1}"""))
                .andExpect(status().isNotFound());

        assertEquals(0, jdbc.queryForObject("select count(*) from memory_info", Integer.class));
    }

    @Test
    void rejectsPersonaRequestWithoutToken() throws Exception {
        mvc.perform(post("/api/personas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"relationshipDescription":"친구,동료","name":"코코","userCallName":"주인"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"relationshipDescription":"친구","name":"","userCallName":"주인"}""",
            """
            {"relationshipDescription":"친구","name":"   ","userCallName":"주인"}""",
            """
            {"relationshipDescription":"친구","name":"코코","userCallName":""}""",
            """
            {"name":"코코","userCallName":"주인"}""",
            """
            {"relationshipDescription":"   ","name":"코코","userCallName":"주인"}""",
            """
            {"relationshipDescription":"친구","name":"코코\""""
    })
    void rejectsInvalidRequest(String body) throws Exception {
        createPersona(loginToken(), body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void acceptsThirtyCharacterName() throws Exception {
        createPersona(loginToken(), """
                {"relationshipDescription":"친구","name":"%s","userCallName":"주인"}
                """.formatted("가".repeat(30)))
                .andExpect(status().isCreated());
    }

    // H2는 이모지를 UTF-16 두 글자로 세므로 이모지 30개 성공 경계는 PostgreSQL에서만 확인할 수 있다
    @ParameterizedTest
    @ValueSource(strings = {"가", "😀"})
    void rejectsThirtyOneCharacterName(String character) throws Exception {
        createPersona(loginToken(), """
                {"relationshipDescription":"친구","name":"%s","userCallName":"주인"}
                """.formatted(character.repeat(31)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    private ResultActions createPersona(String token, String body) throws Exception {
        return mvc.perform(post("/api/personas")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** 실제 생성 API를 거쳐 초안을 준비하고 이후 요청에서 사용할 응답 ID를 꺼냅니다. */
    private long createDraft(String token) throws Exception {
        String response = createPersona(token, """
                {"name":"코코","userCallName":"주인","relationshipDescription":"친구,동료",
                 "personalityDescription":"다정함,호기심 많음","speechStyle":"반말,친근하게"}
                """)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonMapper.builder().build().readTree(response).path("personaId").asLong();
    }

    private String loginToken() throws Exception {
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"persona@example.com","password":"test1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                                 "nickname":"tester","timezone":"Asia/Seoul"}
                                """))
                .andExpect(status().isCreated());

        String login = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"persona@example.com","password":"test1234"}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        return JsonMapper.builder().build().readTree(login).path("accessToken").asText();
    }
}
