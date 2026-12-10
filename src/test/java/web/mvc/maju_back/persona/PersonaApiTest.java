package web.mvc.maju_back.persona;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-persona",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
class PersonaApiTest {

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private PersonaCategoryRepository personaCategoryRepository;

    private MockMvc mvc;
    private Long relationshipCategoryId;
    private Long personalityCategoryId;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();

        // H2는 create-drop으로 빈 테이블만 만들어지므로 카테고리를 직접 넣는다
        relationshipCategoryId = personaCategoryRepository
                .save(new PersonaCategory("반려동물", "설명", PersonaCategoryStatus.RELATIONSHIP)).getId();
        personalityCategoryId = personaCategoryRepository
                .save(new PersonaCategory("다정함", "설명", PersonaCategoryStatus.PERSONALITY)).getId();
    }

    @Test
    void returnsOnlyRelationshipCategories() throws Exception {
        mvc.perform(get("/api/persona-categories")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + loginToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(relationshipCategoryId))
                .andExpect(jsonPath("$[0].name").value("반려동물"));
    }

    @Test
    void rejectsCategoryRequestWithoutToken() throws Exception {
        mvc.perform(get("/api/persona-categories"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createsDraftPersona() throws Exception {
        createPersona(loginToken(), """
                {"categoryId":%d,"name":"코코","userCallName":"주인"}
                """.formatted(relationshipCategoryId))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, startsWith("/api/personas/")))
                .andExpect(jsonPath("$.personaId").isNumber())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.createdAt").value(endsWith("+09:00")));
    }

    @Test
    void rejectsPersonaRequestWithoutToken() throws Exception {
        mvc.perform(post("/api/personas")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categoryId":%d,"name":"코코","userCallName":"주인"}
                                """.formatted(relationshipCategoryId)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsUnknownCategory() throws Exception {
        createPersona(loginToken(), """
                {"categoryId":999,"name":"코코","userCallName":"주인"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERSONA_CATEGORY_NOT_FOUND"))
                .andExpect(jsonPath("$.date").value(endsWith("+09:00")));
    }

    @Test
    void rejectsPersonalityCategory() throws Exception {
        createPersona(loginToken(), """
                {"categoryId":%d,"name":"코코","userCallName":"주인"}
                """.formatted(personalityCategoryId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PERSONA_CATEGORY_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"categoryId":1,"name":"","userCallName":"주인"}""",
            """
            {"categoryId":1,"name":"   ","userCallName":"주인"}""",
            """
            {"categoryId":1,"name":"코코","userCallName":""}""",
            """
            {"name":"코코","userCallName":"주인"}""",
            """
            {"categoryId":"abc","name":"코코","userCallName":"주인"}""",
            """
            {"categoryId":1,"name":"코코\""""
    })
    void rejectsInvalidRequest(String body) throws Exception {
        createPersona(loginToken(), body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void acceptsThirtyCharacterName() throws Exception {
        createPersona(loginToken(), """
                {"categoryId":%d,"name":"%s","userCallName":"주인"}
                """.formatted(relationshipCategoryId, "가".repeat(30)))
                .andExpect(status().isCreated());
    }

    // H2는 이모지를 UTF-16 두 글자로 세므로 이모지 30개 성공 경계는 PostgreSQL에서만 확인할 수 있다
    @ParameterizedTest
    @ValueSource(strings = {"가", "😀"})
    void rejectsThirtyOneCharacterName(String character) throws Exception {
        createPersona(loginToken(), """
                {"categoryId":%d,"name":"%s","userCallName":"주인"}
                """.formatted(relationshipCategoryId, character.repeat(31)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void returnsSamePersonaWhenRetriedWithSameKey() throws Exception {
        String token = loginToken();
        String key = UUID.randomUUID().toString();
        String body = """
                {"categoryId":%d,"name":"코코","userCallName":"주인"}
                """.formatted(relationshipCategoryId);

        long firstId = personaId(createPersona(token, key, body)
                .andExpect(status().isCreated()));
        // 응답을 못 받은 클라이언트가 같은 키로 다시 보낸 상황
        long retriedId = personaId(createPersona(token, key, body)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/personas/" + firstId)));

        assertEquals(firstId, retriedId);
    }

    @Test
    void createsNewPersonaForDifferentKeys() throws Exception {
        String token = loginToken();
        String body = """
                {"categoryId":%d,"name":"코코","userCallName":"주인"}
                """.formatted(relationshipCategoryId);

        long firstId = personaId(createPersona(token, UUID.randomUUID().toString(), body));
        long secondId = personaId(createPersona(token, UUID.randomUUID().toString(), body));

        assertNotEquals(firstId, secondId);
    }

    @Test
    void rejectsInvalidIdempotencyKey() throws Exception {
        createPersona(loginToken(), "abc", """
                {"categoryId":%d,"name":"코코","userCallName":"주인"}
                """.formatted(relationshipCategoryId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    private ResultActions createPersona(String token, String body) throws Exception {
        return mvc.perform(post("/api/personas")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions createPersona(String token, String idempotencyKey, String body) throws Exception {
        return mvc.perform(post("/api/personas")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("Idempotency-Key", idempotencyKey)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private long personaId(ResultActions result) throws Exception {
        String response = result.andReturn().getResponse().getContentAsString();
        return JsonMapper.builder().build().readTree(response).path("personaId").asLong();
    }

    private String loginToken() throws Exception {
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"persona@example.com","password":"test1234",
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
