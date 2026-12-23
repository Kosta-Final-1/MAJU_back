package web.mvc.maju_back.member;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.auth.exception.InvalidSessionException;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.security.JwtTokenService;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-auditing",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
@web.mvc.maju_back.auth.MockSignupVerification
class MemberIntegrationTest {

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private LoginSessionService loginSessionService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void withdrawingRevokesEveryLoginAndBlocksNewLogin() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        String email = "withdraw@example.com";
        String signup = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Test"}
                        """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long memberId = JsonMapper.builder().build().readTree(signup).path("id").asLong();
        String firstToken = loginForSessionTest(mvc, email);
        String secondToken = loginForSessionTest(mvc, email);

        mvc.perform(delete("/api/members/me"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + secondToken))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + firstToken))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + secondToken))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"id":"%s","password":"1234"}
                        """.formatted(email)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        entityManager.flush();
        entityManager.clear();
        Member member = memberRepository.findById(memberId).orElseThrow();
        assertEquals(MemberStatus.DRAWN, member.getStatus());
        assertNotNull(member.getDeletedAt());

        String emailBody = """
                {"email":"%s"}
                """.formatted(email);
        mvc.perform(post("/api/auth/email-availability").contentType(MediaType.APPLICATION_JSON).content(emailBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(true));

        String newSignup = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s","password":"test5678","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"New member"}
                        """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long newMemberId = JsonMapper.builder().build().readTree(newSignup).path("id").asLong();
        assertNotEquals(memberId, newMemberId);

        mvc.perform(post("/api/auth/email-availability").contentType(MediaType.APPLICATION_JSON).content(emailBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void protectedMemberApiReturnsCommonJsonForMissingAndInvalidTokens() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        var withoutToken = get("/api/members/me");
        var invalidToken = get("/api/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer invalid");

        mvc.perform(withoutToken)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("유효한 Access Token이 필요합니다."))
                .andExpect(jsonPath("$.date").value(endsWith("+09:00")));

        mvc.perform(invalidToken)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, containsString("error=\"invalid_token\"")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("유효한 Access Token이 필요합니다."))
                .andExpect(jsonPath("$.date").value(endsWith("+09:00")));
    }

    @Test
    void memberInfoUsesTheAuthenticatedMemberAndOmitsCredentials() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        String signup = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"info@example.com","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Test"}
                        """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        var mapper = JsonMapper.builder().build();
        long memberId = mapper.readTree(signup).path("id").asLong();
        String token = loginForSessionTest(mvc, "info@example.com");

        mvc.perform(get("/api/members/me"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/members/me")
                        .param("memberId", Long.toString(memberId + 1))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.id").value(memberId))
                .andExpect(jsonPath("$.email").value("info@example.com"))
                .andExpect(jsonPath("$.nickname").value("Test"))
                .andExpect(jsonPath("$.profileImageKey").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.timezone").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.createdAt").value(endsWith("+09:00")))
                .andExpect(jsonPath("$.updatedAt").value(endsWith("+09:00")))
                .andExpect(jsonPath("$.passwordHash").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.deletedAt").doesNotHaveJsonPath());

        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void memberCanUpdateNicknameAndBirthday() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"update@example.com","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Before"}
                        """))
                .andExpect(status().isCreated());
        String authorization = "Bearer " + loginForSessionTest(mvc, "update@example.com");

        mvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.birthday").value(org.hamcrest.Matchers.nullValue()));

        mvc.perform(patch("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"birthday":"2000-02-29"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("Before"))
                .andExpect(jsonPath("$.birthday").value("2000-02-29"));

        mvc.perform(patch("/api/members/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"After\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(patch("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"After\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("After"))
                .andExpect(jsonPath("$.birthday").value("2000-02-29"))
                .andExpect(jsonPath("$.timezone").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.updatedAt").value(endsWith("+09:00")));

        for (String invalidBody : List.of(
                "{}", "{\"nickname\":null}", "{\"nickname\":1234}", "{\"nickname\":\"a\"}",
                "{\"birthday\":null}", "{\"birthday\":\"2999-01-01\"}", "{\"birthday\":\"2001-02-29\"}",
                "{\"timezone\":\"Asia/Seoul\"}", "{\"nickname\":\"Oops\",\"role\":\"ADMIN\"}",
                "{\"nickname\":\"Oops\",\"currentPassword\":\"1234\",\"newPassword\":\"abc5678\"}"
        )) {
            mvc.perform(patch("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization)
                            .contentType(MediaType.APPLICATION_JSON).content(invalidBody))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }

        mvc.perform(patch("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nickname":"After","birthday":"2000-03-01"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.birthday").value("2000-03-01"));

        entityManager.clear();
        mvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("After"))
                .andExpect(jsonPath("$.birthday").value("2000-03-01"))
                .andExpect(jsonPath("$.email").value("update@example.com"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void memberCanChangePasswordAndKeepOnlyCurrentSession() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"password@example.com","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Before"}
                                """))
                .andExpect(status().isCreated());
        String otherAuthorization = "Bearer " + loginForSessionTest(mvc, "password@example.com");
        String authorization = "Bearer " + loginForSessionTest(mvc, "password@example.com");

        mvc.perform(patch("/api/members/me/password").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"newPassword":"abc5678"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(patch("/api/members/me/password").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"wrong","newPassword":"abc5678"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURRENT_PASSWORD"));
        mvc.perform(patch("/api/members/me/password").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"1234","newPassword":"abc5678"}
                                """))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("password@example.com"));
        mvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, otherAuthorization))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"password@example.com","password":"1234"}
                                """))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"password@example.com","password":"abc5678"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void passwordChangeReturnsApiErrorWhenAuthorizationIsLostAfterAuthentication(boolean revokeSession)
            throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        String email = "password-logout@example.com";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"password-logout@example.com","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Member"}
                                """))
                .andExpect(status().isCreated());
        String token = loginForSessionTest(mvc, email);
        var authenticatedJwt = jwtDecoder.decode(token);
        Long memberId = Long.valueOf(authenticatedJwt.getSubject());
        UUID sessionId = UUID.fromString(authenticatedJwt.getClaimAsString(JwtTokenService.SESSION_ID_CLAIM));
        String originalHash = memberRepository.findById(memberId).orElseThrow().getPasswordHash();

        entityManager.clear();

        var mvcWithAuthorizationChange = MockMvcBuilders.webAppContextSetup(webContext)
                .addFilters(securityFilterChain, (request, response, chain) -> {
                    if (revokeSession) {
                        loginSessionService.revoke(memberId, sessionId);
                    } else {
                        jdbcTemplate.update("UPDATE public.members SET status = ? WHERE id = ?",
                                MemberStatus.DRAWN.name(), memberId);
                    }
                    chain.doFilter(request, response);
                })
                .build();

        mvcWithAuthorizationChange.perform(patch("/api/members/me/password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"1234","newPassword":"abc5678"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("유효한 Access Token이 필요합니다."))
                .andExpect(jsonPath("$.date").value(endsWith("+09:00")))
                .andExpect(result -> assertTrue(result.getResolvedException() instanceof InvalidSessionException));
        assertEquals(originalHash, memberRepository.findById(memberId).orElseThrow().getPasswordHash());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void revokedSessionCannotModifyOrWithdrawAfterAuthentication(boolean withdraw) throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        String email = "stale-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Member"}
                """.formatted(email))).andExpect(status().isCreated());
        String token = loginForSessionTest(mvc, email);
        var jwt = jwtDecoder.decode(token);
        Long memberId = Long.valueOf(jwt.getSubject());
        UUID sid = UUID.fromString(jwt.getClaimAsString(JwtTokenService.SESSION_ID_CLAIM));
        var interrupted = MockMvcBuilders.webAppContextSetup(webContext)
                .addFilters(securityFilterChain, (request, response, chain) -> {
                    loginSessionService.revoke(memberId, sid);
                    chain.doFilter(request, response);
                }).build();

        var write = withdraw ? delete("/api/members/me") : patch("/api/members/me")
                .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"Changed\"}");
        interrupted.perform(write.header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        entityManager.clear();
        Member member = memberRepository.findById(memberId).orElseThrow();
        assertEquals("Member", member.getNickname());
        assertEquals(MemberStatus.ACTIVE, member.getStatus());
    }

    private String loginForSessionTest(MockMvc mvc, String email) throws Exception {
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"id":"%s","password":"1234"}
                        """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonMapper.builder().build().readTree(login).path("accessToken").asText();
    }

    @Test
    void recordsMemberCreationAndModificationTimes() {
        Member member = new Member("audit@example.com", "test-hash", "감사테스트");
        memberRepository.saveAndFlush(member);

        assertNotNull(member.getCreatedAt());
        assertEquals(member.getCreatedAt(), member.getUpdatedAt());
        assertNull(member.getDeletedAt());

        entityManager.clear();
        Member persisted = memberRepository.findById(member.getId()).orElseThrow();
        var createdAt = persisted.getCreatedAt();
        var updatedAt = persisted.getUpdatedAt();

        ReflectionTestUtils.setField(persisted, "nickname", "수정테스트");
        memberRepository.flush();
        entityManager.clear();

        Member modified = memberRepository.findById(member.getId()).orElseThrow();
        assertEquals(createdAt, modified.getCreatedAt());
        assertTrue(modified.getUpdatedAt().isAfter(updatedAt));
        assertNull(modified.getDeletedAt());
    }
}
