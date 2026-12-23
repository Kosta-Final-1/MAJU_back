package web.mvc.maju_back.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doAnswer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;

@EnabledIfEnvironmentVariable(
        named = "SIGNUP_TEST_DB_URL",
        matches = "jdbc:postgresql://[^/]+/maju_signup_check_[a-z0-9_]+"
)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=${SIGNUP_TEST_DB_URL}",
        "spring.datasource.username=${SIGNUP_TEST_DB_USERNAME}",
        "spring.datasource.password=${SIGNUP_TEST_DB_PASSWORD}",
        "spring.jpa.hibernate.ddl-auto=validate",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@web.mvc.maju_back.auth.MockSignupVerification
class SignupConcurrencyTest {

    private static final int REQUEST_COUNT = 8;

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private MemberRepository memberRepository;

    @Test
    void concurrentSignupCreatesOneMemberAndReturnsConflictToOtherRequests() throws Exception {
        String email = "signup-race-" + UUID.randomUUID() + "@example.com";
        try {
            assertConcurrentSignupCreatesOneMember(email);
            assertEquals(1L, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM public.members WHERE email = ?", Long.class, email
            ));
        } finally {
            jdbcTemplate.update("DELETE FROM public.members WHERE email = ?", email);
        }
    }

    @Test
    void concurrentSignupWithWithdrawnMemberPreservesHistoryAndCreatesOneActiveMember() throws Exception {
        String email = "signup-withdrawn-race-" + UUID.randomUUID() + "@example.com";
        try {
            Long withdrawnId = jdbcTemplate.queryForObject("""
                    INSERT INTO public.members
                        (email, password_hash, nickname, role, status, create_at, update_at, delete_at)
                    VALUES (?, 'unused-hash', 'Withdrawn', 'USER', 'DRAWN',
                            CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    RETURNING id
                    """, Long.class, email);
            assertFalse(memberRepository.existsByEmailAndStatusAndDeletedAtIsNull(email, MemberStatus.ACTIVE));

            assertConcurrentSignupCreatesOneMember(email);

            assertEquals(2L, jdbcTemplate.queryForObject(
                    "SELECT count(*) FROM public.members WHERE email = ?", Long.class, email
            ));
            assertEquals(1L, jdbcTemplate.queryForObject("""
                    SELECT count(*) FROM public.members
                    WHERE id = ? AND email = ? AND status = 'DRAWN' AND delete_at IS NOT NULL
                    """, Long.class, withdrawnId, email));
            assertEquals(1L, jdbcTemplate.queryForObject("""
                    SELECT count(*) FROM public.members
                    WHERE email = ? AND status = 'ACTIVE' AND delete_at IS NULL
                    """, Long.class, email));
        } finally {
            jdbcTemplate.update("DELETE FROM public.members WHERE email = ?", email);
        }
    }

    private void assertConcurrentSignupCreatesOneMember(String email) throws Exception {
        var prechecks = new CountDownLatch(REQUEST_COUNT);

        // Keep every request on the insert path to exercise the actual database constraint.
        doAnswer(invocation -> {
            prechecks.countDown();
            assertTrue(prechecks.await(15, TimeUnit.SECONDS), "All signup requests must reach the precheck");
            return false;
        }).when(memberRepository).existsByEmailAndStatusAndDeletedAtIsNull(email, MemberStatus.ACTIVE);

        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/auth/signup"))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"email":"%s","password":"test1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Member"}
                        """.formatted(email)))
                .build();

        try (var client = HttpClient.newHttpClient()) {
            List<CompletableFuture<HttpResponse<String>>> requests = IntStream.range(0, REQUEST_COUNT)
                    .mapToObj(index -> client.sendAsync(request, HttpResponse.BodyHandlers.ofString()))
                    .toList();
            CompletableFuture.allOf(requests.toArray(CompletableFuture<?>[]::new)).get(35, TimeUnit.SECONDS);
            var responses = requests.stream().map(CompletableFuture::join).toList();

            assertEquals(1, responses.stream().filter(response -> response.statusCode() == 201).count(),
                    () -> "Responses: " + responses);
            var conflicts = responses.stream().filter(response -> response.statusCode() == 409).toList();
            assertEquals(REQUEST_COUNT - 1, conflicts.size(), () -> "Responses: " + responses);
            var json = JsonMapper.builder().build();
            for (var conflict : conflicts) {
                assertEquals("DUPLICATE_EMAIL", json.readTree(conflict.body()).path("code").asText());
            }
        }
    }
}
