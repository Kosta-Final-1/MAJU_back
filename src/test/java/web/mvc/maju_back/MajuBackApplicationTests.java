package web.mvc.maju_back;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.auth.exception.InvalidSessionException;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.image.repository.ImageRepository;
import web.mvc.maju_back.image.storage.LocalImageStorage;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;

import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.security.JwtTokenService;
import web.mvc.maju_back.security.MemberUserDetailsService;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-auditing",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
class MajuBackApplicationTests {

    @TempDir
    static Path imageDirectory;

    @DynamicPropertySource
    static void configureImageTestStorage(DynamicPropertyRegistry registry) {
        registry.add("app.storage.image.directory", () -> imageDirectory.toString());
        String postgresUrl = System.getenv("IMAGE_TEST_DB_URL");
        if (postgresUrl != null) {
            if (!postgresUrl.matches("jdbc:postgresql://[^/]+/maju_image_check_[a-z0-9_]+")) {
                throw new IllegalArgumentException("Use a dedicated image test database");
            }
            registry.add("spring.datasource.url", () -> postgresUrl);
            registry.add("spring.datasource.username", () -> System.getenv("IMAGE_TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv("IMAGE_TEST_DB_PASSWORD"));
            registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        }
    }

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private LoginSessionService loginSessionService;

    @Autowired
    private MemberUserDetailsService memberUserDetailsService;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private JwtDecoder jwtDecoder;

    @MockitoSpyBean
    private LocalImageStorage imageStorage;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void anonymousEmailAvailabilityReflectsRegistrationAndNormalizesEmail() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        String path = "/api/auth/email-availability";
        String email = "availability-" + UUID.randomUUID() + "@example.com";

        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.available").value(true));

        memberRepository.saveAndFlush(new Member(email, "unused-password-hash", "Test"));

        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"  %s  "}
                                """.formatted(email.replace("@example.com", "@EXAMPLE.COM"))))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.available").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"email\":null}", "{\"email\":\"  \"}", "{\"email\":\"invalid-email\"}"})
    void anonymousEmailAvailabilityRejectsInvalidInput(String body) throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();

        mvc.perform(post("/api/auth/email-availability").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void authenticatesMemberAndIssuesThirtyMinuteJwt() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        var mapper = JsonMapper.builder().build();

        String signup = mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"login@example.com","password":"1234","nickname":"Test"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long memberId = mapper.readTree(signup).path("id").asLong();

        String login = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":" LOGIN@EXAMPLE.COM ","password":"1234"}
                                """))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(1800))
                .andReturn().getResponse().getContentAsString();

        var token = jwtDecoder.decode(mapper.readTree(login).path("accessToken").asText());
        assertEquals(Long.toString(memberId), token.getSubject());
        assertEquals("maju-back", token.getClaimAsString("iss"));
        assertEquals(Duration.ofMinutes(30), Duration.between(token.getIssuedAt(), token.getExpiresAt()));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"login@example.com","password":"9999"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"unknown@example.com","password":"1234"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"login@example.com","password":1234}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        Member member = memberRepository.findById(memberId).orElseThrow();
        ReflectionTestUtils.setField(member, "deletedAt", Instant.now());
        memberRepository.flush();
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"login@example.com","password":"1234"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void logoutRevokesOnlyTheSessionInTheAccessToken() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"logout@example.com","password":"1234","nickname":"Test"}
                        """))
                .andExpect(status().isCreated());

        String firstToken = loginForSessionTest(mvc, "logout@example.com");
        String secondToken = loginForSessionTest(mvc, "logout@example.com");
        assertNotEquals(
                jwtDecoder.decode(firstToken).getClaimAsString("sid"),
                jwtDecoder.decode(secondToken).getClaimAsString("sid")
        );

        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + firstToken))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + firstToken))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + secondToken))
                .andExpect(status().isNoContent());
    }

    @Test
    void withdrawingRevokesEveryLoginAndBlocksNewLogin() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        String email = "withdraw@example.com";
        String signup = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s","password":"1234","nickname":"Test"}
                        """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long memberId = JsonMapper.builder().build().readTree(signup).path("id").asLong();
        String firstToken = loginForSessionTest(mvc, email);
        String secondToken = loginForSessionTest(mvc, email);

        mvc.perform(delete("/api/members/me"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/members/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + firstToken))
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
                        {"email":"%s","password":"test5678","nickname":"New member"}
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
                        {"email":"info@example.com","password":"1234","nickname":"Test"}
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
                        {"email":"update@example.com","password":"1234","nickname":"Before"}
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
    void sessionIssuanceRejectsCredentialsVerifiedBeforePasswordChange() {
        String email = "stale-password@example.com";
        Member member = memberRepository.saveAndFlush(new Member(email, "old-hash", "Member"));
        var principal = memberUserDetailsService.loadUserByUsername(email);
        principal.eraseCredentials();
        jdbcTemplate.update("UPDATE public.members SET password_hash = ? WHERE id = ?", "new-hash", member.getId());

        assertThrows(BadCredentialsException.class, () -> jwtTokenService.issueAccessToken(principal));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void rolledBackLoginRemovesNewRedisSession() {
        record IssuedSession(UUID sessionId, Long memberId) {}

        IssuedSession session = transactionTemplate.execute(transaction -> {
            String email = "rollback-" + UUID.randomUUID() + "@example.com";
            Member member = memberRepository.saveAndFlush(new Member(email, "hash", "Member"));
            var principal = memberUserDetailsService.loadUserByUsername(email);
            Instant issuedAt = Instant.now();
            UUID sessionId = loginSessionService.open(principal, issuedAt, issuedAt.plusSeconds(60));
            assertTrue(loginSessionService.isActive(sessionId, member.getId()));

            transaction.setRollbackOnly();
            return new IssuedSession(sessionId, member.getId());
        });

        assertNotNull(session);
        assertFalse(loginSessionService.isActive(session.sessionId(), session.memberId()));
        assertTrue(memberRepository.findById(session.memberId()).isEmpty());
    }

    @Test
    void memberCanChangePasswordAndKeepOnlyCurrentSession() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"password@example.com","password":"1234","nickname":"Before"}
                                """))
                .andExpect(status().isCreated());
        String authorization = "Bearer " + loginForSessionTest(mvc, "password@example.com");
        String otherAuthorization = "Bearer " + loginForSessionTest(mvc, "password@example.com");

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
                                {"email":"password-logout@example.com","password":"1234","nickname":"Member"}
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
                        loginSessionService.revoke(sessionId);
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

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void imageCanBeCreatedReadAndReplacedIndependentlyOfMember() throws Exception {
        String ownerEmail = "image-" + UUID.randomUUID() + "@example.com";
        String otherEmail = "image-" + UUID.randomUUID() + "@example.com";

        try {
            verifyImageLifecycle(ownerEmail, otherEmail);
        } finally {
            transactionTemplate.executeWithoutResult(transaction -> {
                jdbcTemplate.update("""
                        DELETE FROM public.images
                        WHERE owner_id IN (SELECT id FROM public.members WHERE email IN (?, ?))
                        """, ownerEmail, otherEmail);
                jdbcTemplate.queryForList("SELECT id FROM public.members WHERE email IN (?, ?)",
                        Long.class, ownerEmail, otherEmail)
                        .forEach(memberId -> loginSessionService.revokeAll(memberId, Instant.now()));
                jdbcTemplate.update("DELETE FROM public.members WHERE email IN (?, ?)", ownerEmail, otherEmail);
            });
        }
    }

    private void verifyImageLifecycle(String ownerEmail, String otherEmail) throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s","password":"1234","nickname":"Test"}
                        """.formatted(ownerEmail)))
                .andExpect(status().isCreated());
        String authorization = "Bearer " + loginForSessionTest(mvc, ownerEmail);
        String collection = "/api/images";

        var output = new ByteArrayOutputStream();
        var pixels = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        assertTrue(ImageIO.write(pixels, "png", output));
        int maxImageSize = 5 * 1024 * 1024;
        byte[] atLimit = Arrays.copyOf(output.toByteArray(), maxImageSize);
        var firstFile = new MockMultipartFile("file", "first.png", "image/png", atLimit);
        mvc.perform(multipart(HttpMethod.POST, collection).file(firstFile))
                .andExpect(status().isUnauthorized());

        var mapper = JsonMapper.builder().build();
        var created = mvc.perform(multipart(HttpMethod.POST, collection).file(firstFile)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.createdAt").value(endsWith("+09:00")))
                .andReturn().getResponse();
        long imageId = mapper.readTree(created.getContentAsString()).path("id").asLong();
        String path = collection + "/" + imageId;
        assertEquals(path, created.getHeader(HttpHeaders.LOCATION));
        mvc.perform(get(collection + "/invalid-id").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        String firstKey = imageRepository.findById(imageId).orElseThrow().getStoragePath();
        Path firstImage = imageDirectory.resolve(firstKey);
        byte[] firstImageBytes = Files.readAllBytes(firstImage);

        var oversized = new MockMultipartFile(
                "file", "large.png", "image/png", Arrays.copyOf(atLimit, maxImageSize + 1)
        );
        mvc.perform(multipart(HttpMethod.PUT, path).file(oversized)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));

        var invalid = new MockMultipartFile("file", "invalid.png", "image/png", new byte[] {1, 2, 3});
        mvc.perform(multipart(HttpMethod.PUT, path).file(invalid)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_IMAGE"));

        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s","password":"1234","nickname":"Test"}
                        """.formatted(otherEmail)))
                .andExpect(status().isCreated());
        String otherAuthorization = "Bearer " + loginForSessionTest(mvc, otherEmail);
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, otherAuthorization))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
        mvc.perform(multipart(HttpMethod.PUT, path).file(firstFile)
                        .header(HttpHeaders.AUTHORIZATION, otherAuthorization))
                .andExpect(status().isNotFound());

        output.reset();
        pixels.setRGB(0, 0, 0xFF0000);
        assertTrue(ImageIO.write(pixels, "jpeg", output));
        var secondFile = new MockMultipartFile("file", "second.jpeg", "image/jpeg", output.toByteArray());
        var readingOldImage = new CountDownLatch(1);
        var allowRead = new CountDownLatch(1);
        doAnswer(invocation -> {
            readingOldImage.countDown();
            assertTrue(allowRead.await(10, TimeUnit.SECONDS));
            return invocation.callRealMethod();
        }).when(imageStorage).read(firstKey);

        try (var threads = Executors.newFixedThreadPool(2)) {
            var read = threads.submit(() -> mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, authorization))
                    .andExpect(status().isOk()).andExpect(content().bytes(firstImageBytes)));
            try {
                assertTrue(readingOldImage.await(10, TimeUnit.SECONDS));
                var replacement = threads.submit(() -> mvc.perform(multipart(HttpMethod.PUT, path).file(secondFile)
                                .header(HttpHeaders.AUTHORIZATION, authorization))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.id").isNumber())
                        .andExpect(jsonPath("$.id").value(imageId)));
                assertThrows(TimeoutException.class, () -> replacement.get(350, TimeUnit.MILLISECONDS));
                allowRead.countDown();
                read.get(10, TimeUnit.SECONDS);
                replacement.get(10, TimeUnit.SECONDS);
            } finally {
                allowRead.countDown();
            }
        }
        String secondKey = imageRepository.findById(imageId).orElseThrow().getStoragePath();
        assertNotEquals(firstKey, secondKey);
        assertFalse(Files.exists(firstImage));
        byte[] secondImageBytes = Files.readAllBytes(imageDirectory.resolve(secondKey));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG))
                .andExpect(content().bytes(secondImageBytes));

        mvc.perform(patch("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"ImageTest\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageKey").doesNotHaveJsonPath());
        mvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profileImageKey").doesNotHaveJsonPath());
        mvc.perform(get("/api/members/me/profile-image").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNotFound());
        mvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer")))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.date").value(endsWith("+09:00")));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.date").value(endsWith("+09:00")));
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
