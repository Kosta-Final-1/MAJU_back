package web.mvc.maju_back.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncodingException;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.member.domain.Member;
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
@web.mvc.maju_back.auth.MockSignupVerification
class AuthIntegrationTest {

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private LoginSessionService loginSessionService;

    @Autowired
    private MemberUserDetailsService memberUserDetailsService;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private JwtDecoder jwtDecoder;

    @MockitoSpyBean
    private JwtEncoder jwtEncoder;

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
                                {"email":"login@example.com","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Test"}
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
    void latestLoginInvalidatesPreviousTokenAndAllowsLogout() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"logout@example.com","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Test"}
                        """))
                .andExpect(status().isCreated());

        String firstToken = loginForSessionTest(mvc, "logout@example.com");
        String firstId = jwtDecoder.decode(firstToken).getClaimAsString("sid");
        String secondToken = loginForSessionTest(mvc, "logout@example.com");
        assertNotEquals(
                firstId,
                jwtDecoder.decode(secondToken).getClaimAsString("sid")
        );

        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + firstToken))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + secondToken))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + secondToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void tokenEncodingFailureReturnsLoginFailureWithoutToken() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        String email = "failed-login-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Member"}
                """.formatted(email))).andExpect(status().isCreated());
        try {
            doThrow(new JwtEncodingException("internal signing error")).when(jwtEncoder).encode(any());
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                    {"id":"%s","password":"1234"}
                    """.formatted(email)))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("LOGIN_FAILED"))
                    .andExpect(jsonPath("$.message").value("로그인에 실패했습니다. 잠시 후 다시 로그인해 주세요."))
                    .andExpect(jsonPath("$.accessToken").doesNotExist());
        } finally {
            jdbcTemplate.update("DELETE FROM public.members WHERE email = ?", email);
        }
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

    private String loginForSessionTest(MockMvc mvc, String email) throws Exception {
        String login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"id":"%s","password":"1234"}
                        """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonMapper.builder().build().readTree(login).path("accessToken").asText();
    }
}
