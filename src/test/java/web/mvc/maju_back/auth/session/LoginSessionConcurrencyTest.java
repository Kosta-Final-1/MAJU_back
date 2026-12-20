package web.mvc.maju_back.auth.session;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import web.mvc.maju_back.auth.exception.InvalidSessionException;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.dto.MemberPasswordChangeRequest;
import web.mvc.maju_back.member.dto.MemberUpdateRequest;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.member.service.MemberService;
import web.mvc.maju_back.security.MemberUserDetailsService;
import web.mvc.maju_back.security.MemberUserDetailsService.MemberPrincipal;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-session-concurrency",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=web.mvc.maju_back.auth.session.LoginSessionConcurrencyTest$LockCounter",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
class LoginSessionConcurrencyTest {

    private static final String OLD_PASSWORD = "old1234";
    private static final String NEW_PASSWORD = "new1234";

    @DynamicPropertySource
    static void configurePostgresTestDatabase(DynamicPropertyRegistry registry) {
        String postgresUrl = System.getenv("SESSION_TEST_DB_URL");
        if (postgresUrl != null) {
            if (!postgresUrl.matches("jdbc:postgresql://[^/]+/maju_session_check_[a-z0-9_]+")) {
                throw new IllegalArgumentException("Use a dedicated session test database");
            }
            registry.add("spring.datasource.url", () -> postgresUrl);
            registry.add("spring.datasource.username", () -> System.getenv("SESSION_TEST_DB_USERNAME"));
            registry.add("spring.datasource.password", () -> System.getenv("SESSION_TEST_DB_PASSWORD"));
        }
    }

    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private MemberUserDetailsService userDetailsService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private LoginSessionService sessionService;
    @Autowired
    private MemberService memberService;
    @Autowired
    private TransactionTemplate transactionTemplate;

    @MockitoSpyBean
    private LoginSessionRepository sessionRepository;

    public static class LockCounter implements StatementInspector {
        private static final ThreadLocal<Integer> count = new ThreadLocal<>();

        @Override
        public String inspect(String sql) {
            String query = sql.toLowerCase(Locale.ROOT);
            if (count.get() != null && query.contains("members")
                    && (query.contains("for update") || query.contains("for no key update"))) {
                count.set(count.get() + 1);
            }
            return sql;
        }
    }

    private Long memberId;
    private MemberPrincipal originalPrincipal;
    private UUID currentSession;
    private UUID previousSession;

    @BeforeEach
    void createMemberAndSessions() {
        String email = "session-test-" + UUID.randomUUID() + "@example.com";
        Member member = memberRepository.saveAndFlush(
                new Member(email, passwordEncoder.encode(OLD_PASSWORD), "Member")
        );
        memberId = member.getId();
        originalPrincipal = userDetailsService.loadUserByUsername(email);
        previousSession = open(originalPrincipal);
        currentSession = open(originalPrincipal);
    }

    @AfterEach
    void cleanUp() {
        if (memberId != null) {
            sessionRepository.revokeAll(memberId);
            memberRepository.deleteById(memberId);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void staleLoginWaitsForMemberChangeAndIsRejected(boolean withdraw) throws Exception {
        try (var executor = Executors.newSingleThreadExecutor()) {
            Future<UUID> pendingLogin = transactionTemplate.execute(transaction -> {
                changeMember(withdraw);

                CountDownLatch started = new CountDownLatch(1);
                Future<UUID> login = executor.submit(() -> {
                    started.countDown();
                    return open(originalPrincipal);
                });
                assertBlocked(started, login);
                return login;
            });

            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> pendingLogin.get(10, TimeUnit.SECONDS));
            assertThat(failure.getCause()).isInstanceOf(BadCredentialsException.class);
            assertThat(sessionService.isActive(previousSession, memberId)).isFalse();
            assertThat(sessionService.isActive(currentSession, memberId)).isEqualTo(!withdraw);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void memberWriteWaitingForNewLoginRejectsOldSession(boolean withdraw) throws Exception {
        try (var executor = Executors.newSingleThreadExecutor()) {
            AtomicReference<UUID> latest = new AtomicReference<>();
            Future<?> pending = transactionTemplate.execute(transaction -> {
                latest.set(sessionService.open(originalPrincipal, Instant.now(), Instant.now().plusSeconds(60)));
                CountDownLatch started = new CountDownLatch(1);
                Future<?> write = executor.submit(() -> {
                    started.countDown();
                    if (withdraw) {
                        memberService.withdraw(memberId, currentSession);
                    } else {
                        memberService.updateMe(memberId, currentSession, new MemberUpdateRequest("Changed", null));
                    }
                });
                assertBlocked(started, write);
                return write;
            });

            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> pending.get(10, TimeUnit.SECONDS));
            assertThat(failure.getCause()).isInstanceOf(InvalidSessionException.class);
            assertOriginalMemberState();
            assertThat(memberRepository.findById(memberId).orElseThrow().getNickname()).isEqualTo("Member");
            assertThat(sessionService.isActive(latest.get(), memberId)).isTrue();
        }
    }

    @Test
    void passwordChangeWaitsForLogoutAndRejectsRevokedSession() throws Exception {
        try (var executor = Executors.newSingleThreadExecutor()) {
            Future<?> pendingPasswordChange = transactionTemplate.execute(transaction -> {
                sessionService.revoke(memberId, currentSession);

                CountDownLatch started = new CountDownLatch(1);
                Future<?> change = executor.submit(() -> {
                    started.countDown();
                    changeMember(false);
                });
                assertBlocked(started, change);
                return change;
            });

            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> pendingPasswordChange.get(10, TimeUnit.SECONDS));
            assertThat(failure.getCause()).isInstanceOf(InvalidSessionException.class);
            assertThat(sessionService.isActive(currentSession, memberId)).isFalse();
            assertThat(sessionService.isActive(previousSession, memberId)).isFalse();
            assertOriginalMemberState();
        }
    }

    @Test
    void logoutWaitsForPasswordChangeToCommit() throws Exception {
        try (var executor = Executors.newSingleThreadExecutor()) {
            Future<?> pendingLogout = transactionTemplate.execute(transaction -> {
                changeMember(false);

                CountDownLatch started = new CountDownLatch(1);
                Future<?> logout = executor.submit(() -> {
                    started.countDown();
                    sessionService.revoke(memberId, currentSession);
                });
                assertBlocked(started, logout);
                assertThat(sessionService.isActive(currentSession, memberId)).isTrue();
                return logout;
            });

            pendingLogout.get(10, TimeUnit.SECONDS);
            assertThat(sessionService.isActive(currentSession, memberId)).isFalse();
            assertThat(sessionService.isActive(previousSession, memberId)).isFalse();
            assertThat(passwordEncoder.matches(NEW_PASSWORD,
                    memberRepository.findById(memberId).orElseThrow().getPasswordHash())).isTrue();
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void redisRevocationFailureRollsBackMemberChange(boolean withdraw) {
        RedisConnectionFailureException failure = new RedisConnectionFailureException("Redis unavailable");
        if (withdraw) {
            doThrow(failure).doCallRealMethod().when(sessionRepository).revokeAll(memberId);
        } else {
            doThrow(failure).when(sessionRepository).revokeOthers(memberId, currentSession);
        }

        assertThrows(RedisConnectionFailureException.class, () -> changeMember(withdraw));

        assertOriginalMemberState();
        assertThat(sessionService.isActive(currentSession, memberId)).isTrue();
        assertThat(sessionService.isActive(previousSession, memberId)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rolledBackMemberChangeKeepsRevokedSessionsInactive(boolean withdraw) {
        transactionTemplate.executeWithoutResult(transaction -> {
            changeMember(withdraw);
            transaction.setRollbackOnly();
        });

        assertOriginalMemberState();
        assertThat(sessionService.isActive(previousSession, memberId)).isFalse();
        assertThat(sessionService.isActive(currentSession, memberId)).isEqualTo(!withdraw);
    }

    @Test
    void unconfirmedRedisSaveIsCleanedUp() {
        AtomicReference<UUID> attemptedSession = new AtomicReference<>();
        doAnswer(invocation -> {
            attemptedSession.set(invocation.getArgument(0));
            invocation.callRealMethod();
            throw new RedisConnectionFailureException("Save response lost");
        }).when(sessionRepository).save(any(UUID.class), eq(memberId), any(Instant.class), any(Instant.class));

        assertThrows(RedisConnectionFailureException.class, () -> open(originalPrincipal));

        assertThat(attemptedSession.get()).isNotNull();
        assertThat(sessionService.isActive(attemptedSession.get(), memberId)).isFalse();
        // 저장 응답 유실 시 이미 폐기된 이전 토큰을 재활성화하지 않습니다.
        assertThat(sessionService.isActive(currentSession, memberId)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"profile", "password", "withdraw"})
    void memberChangeLocksOnce(String action) {
        LockCounter.count.set(0);
        try {
            if (action.equals("profile")) {
                memberService.updateMe(memberId, currentSession, new MemberUpdateRequest("Changed", null));
            } else {
                changeMember(action.equals("withdraw"));
            }
            assertThat(LockCounter.count.get()).isEqualTo(1);
        } finally {
            LockCounter.count.remove();
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SESSION_TEST_DB_URL", matches = "jdbc:postgresql:.*")
    void postgresLockTimeoutPreservesSessionAndPermitsRetry() {
        try (var executor = Executors.newSingleThreadExecutor()) {
            transactionTemplate.executeWithoutResult(transaction -> {
                memberRepository.findIdForUpdate(memberId).orElseThrow();
                Future<?> blocked = executor.submit(() -> sessionService.revoke(memberId, currentSession));
                ExecutionException failure = assertThrows(ExecutionException.class,
                        () -> blocked.get(8, TimeUnit.SECONDS));
                assertThat(failure.getCause()).isInstanceOf(PessimisticLockingFailureException.class)
                        .hasRootCauseInstanceOf(java.sql.SQLException.class);
                assertThat(sessionService.isActive(currentSession, memberId)).isTrue();
            });
            sessionService.revoke(memberId, currentSession);
            assertThat(sessionService.isActive(currentSession, memberId)).isFalse();
        }
    }

    @Test
    void concurrentLoginsLeaveOnlyOneActiveSession() throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            var first = executor.submit(() -> { start.await(); return open(originalPrincipal); });
            var second = executor.submit(() -> { start.await(); return open(originalPrincipal); });
            start.countDown();
            UUID a = first.get(10, TimeUnit.SECONDS);
            UUID b = second.get(10, TimeUnit.SECONDS);
            assertThat(sessionService.isActive(a, memberId)).isNotEqualTo(sessionService.isActive(b, memberId));
            assertThat(sessionService.isActive(currentSession, memberId)).isFalse();
        }
    }

    private UUID open(MemberPrincipal principal) {
        Instant now = Instant.now();
        return sessionService.open(principal, now, now.plusSeconds(60));
    }

    private void changeMember(boolean withdraw) {
        if (withdraw) {
            memberService.withdraw(memberId, currentSession);
        } else {
            memberService.changePassword(memberId, currentSession,
                    new MemberPasswordChangeRequest(OLD_PASSWORD, NEW_PASSWORD));
        }
    }

    private void assertOriginalMemberState() {
        Member member = memberRepository.findById(memberId).orElseThrow();
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.getDeletedAt()).isNull();
        assertThat(passwordEncoder.matches(OLD_PASSWORD, member.getPasswordHash())).isTrue();
    }

    private void assertBlocked(CountDownLatch started, Future<?> future) {
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting for concurrent request", exception);
        }
        assertThrows(TimeoutException.class, () -> future.get(300, TimeUnit.MILLISECONDS));
    }
}
