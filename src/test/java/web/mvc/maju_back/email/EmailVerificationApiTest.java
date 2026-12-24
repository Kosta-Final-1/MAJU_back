package web.mvc.maju_back.email;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import jakarta.servlet.ServletException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.common.mail.MailDeliveryException;
import web.mvc.maju_back.common.mail.MailService;
import web.mvc.maju_back.member.domain.Member;
import org.springframework.security.crypto.password.PasswordEncoder;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;
import web.mvc.maju_back.email.service.SignupVerificationMail;
import web.mvc.maju_back.member.repository.MemberRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:verification-api",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.data.redis.database=1",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.email.verification.hmac-key=AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
})
@Transactional
class EmailVerificationApiTest {
    private static final String ISSUE = "/api/auth/email-verifications";
    private static final String CONFIRM = ISSUE + "/confirm";
    private static final String SIGNUP = "/api/auth/signup";

    @Autowired MemberRepository members;
    @Autowired EmailVerificationRepository store;
    @MockitoBean SignupVerificationMail mail;
    @MockitoBean MailService resetMail;
    @Autowired PasswordEncoder encoder;
    private static final String RESET = "/api/auth/password-resets";
    private MockMvc mvc;
    private final String email = UUID.randomUUID() + "@example.com";
    private UUID verificationId;
    private final AtomicReference<String> code = new AtomicReference<>();

    @BeforeEach
    void setup(@Autowired WebApplicationContext context, @Autowired FilterChainProxy security) {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(security).build();
        doAnswer(call -> {
            code.set(call.getArgument(1));
            return null;
        }).when(mail).send(eq(email), anyString());
    }

    private ResultActions send(String path, String json) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json)
                .with(req -> { req.setRemoteAddr("test-" + email); return req; }));
    }

    @Test
    void resetDeliveryFailureAndUnknownEmailHaveSameStatusAndCooldown() throws Exception {
        members.saveAndFlush(new Member(email, "old", "Test"));
        doThrow(new MailDeliveryException()).when(resetMail).sendNotice(eq(email), any(), any(), any(), any());
        for (String address : new String[]{email, "unknown-" + email}) {
            String body = "{\"email\":\"" + address + "\"}";
            send(RESET, body).andExpect(status().isOk()).andExpect(jsonPath("$.verificationId").isString());
            send(RESET, body).andExpect(status().isTooManyRequests())
                    .andExpect(jsonPath("$.code").value("VERIFICATION_RATE_LIMITED"));
        }
        verify(resetMail).sendNotice(eq(email), any(), any(), any(), any());
        verifyNoMoreInteractions(resetMail);
    }

    @Test
    void passwordResetConfirmsOnceThroughPublicApi() throws Exception {
        var member = members.saveAndFlush(new Member(email, "old", "Test"));
        doAnswer(call -> {
            code.set(call.getArgument(3));
            return null;
        }).when(resetMail).sendNotice(eq(email), any(), any(), any(), any());
        String response = send(RESET, "{\"email\":\"" + email + "\"}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String id = JsonMapper.builder().build().readTree(response).path("verificationId").asText();
        String body = """
                {"email":"%s","verificationId":"%s","verificationCode":"%s","newPassword":"new123"}
                """.formatted(email, id, code.get());
        send(RESET + "/confirm", body).andExpect(status().isNoContent());
        assertThat(encoder.matches("new123", member.getPasswordHash())).isTrue();
        send(RESET + "/confirm", body).andExpect(status().isGone());
    }

    private ResultActions issue() throws Exception {
        return send(ISSUE, """
                {"email":" %s "}
                """.formatted(email.toUpperCase(java.util.Locale.ROOT))).andDo(result -> {
            if (result.getResponse().getStatus() == 200) {
                String body = result.getResponse().getContentAsString();
                verificationId = UUID.fromString(JsonMapper.builder().build().readTree(body)
                        .path("verificationId").asText());
            }
        });
    }

    private ResultActions confirm(String value) throws Exception {
        return confirm(verificationId, value);
    }

    private ResultActions confirm(UUID id, String value) throws Exception {
        return send(CONFIRM, """
                {"email":"%s","verificationId":"%s","verificationCode":"%s"}
                """.formatted(email, id, value));
    }

    private ResultActions signup(String address, String token) throws Exception {
        return send(SIGNUP, """
                {"email":"%s","password":"test1234","nickname":"Member","verificationToken":"%s"}
                """.formatted(address, token));
    }

    @Test
    void verifiesBeforeSignupAndRejectsDuplicateWithoutSending() throws Exception {
        issue().andExpect(status().isOk()).andExpect(jsonPath("$.expiresInSeconds").isNumber())
                .andExpect(jsonPath("$.verificationCode").doesNotExist());
        issue().andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        confirm("000000".equals(code.get()) ? "111111" : "000000").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_VERIFICATION_CODE"));
        String json = confirm(code.get()).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.expiresInSeconds").value(1800))
                .andReturn().getResponse().getContentAsString();
        String token = JsonMapper.builder().build().readTree(json).path("verificationToken").asText();
        confirm(code.get()).andExpect(status().isGone());
        assertThat(members.isEmailAvailable(email)).isTrue();
        signup("another@example.com", token).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_VERIFICATION_TOKEN"));
        signup(email, token).andExpect(status().isCreated());
        assertThat(members.isEmailAvailable(email)).isFalse();
        assertThat(store.consume(email, token)).isEqualTo(EmailVerificationRepository.Consumption.MISSING);
        issue().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
        verify(mail, times(1)).send(eq(email), anyString());
    }

    @Test
    void invalidOrMissingCredentialsNeverCreateAccount() throws Exception {
        send(SIGNUP, """
                {"email":"%s","password":"1234","nickname":"Test"}
                """.formatted(email)).andExpect(status().isBadRequest());
        signup(email, "a".repeat(43)).andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("VERIFICATION_TOKEN_EXPIRED"));
        send(ISSUE, "{\"email\":\"invalid\"}").andExpect(status().isBadRequest());
        confirm(UUID.randomUUID(), "12").andExpect(status().isBadRequest());
        assertThat(members.isEmailAvailable(email)).isTrue();
        verifyNoInteractions(mail);
    }

    @Test
    void deliveryFailureReleasesCooldown() throws Exception {
        doThrow(new MailDeliveryException()).doNothing().when(mail).send(eq(email), anyString());
        issue().andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("VERIFICATION_UNAVAILABLE"));
        issue().andExpect(status().isOk());
    }

    @Test
    void countsIpEvenWhenCooldownRejectsIssuance() throws Exception {
        issue().andExpect(status().isOk());
        issue().andExpect(status().isTooManyRequests());
        for (int i = 2; i < 30; i++) {
            assertThat(store.countIpRequest("test-" + email)).isZero();
        }
        issue().andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("VERIFICATION_RATE_LIMITED"))
                .andExpect(result -> assertThat(Long.parseLong(
                        result.getResponse().getHeader("Retry-After"))).isGreaterThan(60));
        verify(mail).send(eq(email), anyString());
    }

    @Test
    void missingOrUnrelatedIdCannotSpendAnotherIssuesAttempts() throws Exception {
        issue().andExpect(status().isOk());
        send(CONFIRM, """
                {"email":"%s","verificationCode":"%s"}
                """.formatted(email, code.get())).andExpect(status().isBadRequest());
        UUID other = UUID.randomUUID();
        for (int i = 0; i < 5; i++) {
            confirm(other, code.get()).andExpect(status().isGone())
                    .andExpect(jsonPath("$.code").value("VERIFICATION_EXPIRED"));
        }
        confirm(code.get()).andExpect(status().isOk());
    }

    private String verifiedToken() throws Exception {
        issue().andExpect(status().isOk());
        String json = confirm(code.get()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonMapper.builder().build().readTree(json).path("verificationToken").asText();
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void oneRealTokenCreatesOnlyOneMember(@Autowired JdbcTemplate jdbc) throws Exception {
        String token = verifiedToken();
        var barrier = new CyclicBarrier(2);
        Callable<Integer> request = () -> {
            barrier.await(10, TimeUnit.SECONDS);
            return signup(email, token).andReturn().getResponse().getStatus();
        };
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = pool.submit(request);
            var second = pool.submit(request);
            var statuses = java.util.List.of(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            // 두 번째 요청이 첫 커밋 후 중복 검사를 하면 409, 그 전에 토큰을 조회하면 410이다.
            assertThat(statuses).containsOnlyOnce(201).allMatch(s -> s == 201 || s == 409 || s == 410);
            assertThat(jdbc.queryForObject("select count(*) from members where email = ?", Long.class, email))
                    .isEqualTo(1L);
            assertThat(store.consume(email, token)).isEqualTo(EmailVerificationRepository.Consumption.MISSING);
        } finally {
            jdbc.update("delete from members where email = ?", email);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedInsertRollsBackMemberButDoesNotRestoreToken(@Autowired JdbcTemplate jdbc) throws Exception {
        String token = verifiedToken();
        // 이 테스트 전용 H2 스키마에서 INSERT만 실패시킨다.
        jdbc.execute("alter table members add constraint deny_test_signup check (nickname <> 'Member')");
        try {
            assertThatThrownBy(() -> signup(email, token))
                    .isInstanceOf(ServletException.class).hasCauseInstanceOf(DataIntegrityViolationException.class);
        } finally {
            jdbc.execute("alter table members drop constraint deny_test_signup");
        }
        assertThat(members.isEmailAvailable(email)).isTrue();
        signup(email, token).andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("VERIFICATION_TOKEN_EXPIRED"));
        assertThat(members.isEmailAvailable(email)).isTrue();
    }
}
