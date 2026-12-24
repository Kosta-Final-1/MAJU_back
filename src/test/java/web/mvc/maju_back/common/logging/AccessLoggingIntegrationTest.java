package web.mvc.maju_back.common.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.auth.dto.SignupRequest;
import web.mvc.maju_back.auth.exception.DuplicateEmailException;
import web.mvc.maju_back.auth.service.AuthService;
import web.mvc.maju_back.chat.client.EmbeddingClient;
import web.mvc.maju_back.chat.ai.ChatReplyGenerator;
import web.mvc.maju_back.memory.service.MemoryService;
import web.mvc.maju_back.persona.analysis.ai.KakaoAnalysisClient;
import web.mvc.maju_back.common.logging.filter.RequestLoggingFilter;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:access-logging",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
@web.mvc.maju_back.auth.MockSignupVerification
class AccessLoggingIntegrationTest {
    @MockitoBean
    private LoginSessionService sessions;

    @Test
    void onlyHealthGetIsPublic(@Autowired WebApplicationContext context,
            @Autowired FilterChainProxy security, @Autowired RequestLoggingFilter logging) throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(logging, security).build();
        var result = mvc.perform(get("/api/health")).andExpect(status().isOk()).andReturn();
        assertThat(result.getResponse().getContentAsByteArray()).isEmpty();
        mvc.perform(post("/api/health")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/personas")).andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void duplicateSignupRollsBackOuterTransaction(@Autowired AuthService auth,
            @Autowired TransactionTemplate transaction) {
        var signup = new SignupRequest("rollback-log@example.com", "1234", "Test", "a".repeat(43));
        assertThrows(DuplicateEmailException.class, () -> transaction.executeWithoutResult(status -> {
            auth.signup(signup);
            assertThat(auth.isEmailAvailable(signup.email())).isFalse();
            auth.signup(signup);
        }));
        assertThat(auth.isEmailAvailable(signup.email())).isTrue();
    }

    @Test
    void proxiesServicesAndExternalClients(@Autowired MemoryService memory,
            @Autowired ChatReplyGenerator reply, @Autowired KakaoAnalysisClient analysis,
            @Autowired EmbeddingClient embedding) {
        assertThat(AopUtils.isAopProxy(memory)).isTrue();
        assertThat(AopUtils.isAopProxy(reply)).isTrue();
        assertThat(AopUtils.isAopProxy(analysis)).isTrue();
        assertThat(AopUtils.isAopProxy(embedding)).isTrue();
    }

    @Test
    void logsLoginAndJwtThenResetsIdentityOnSameThread(
            @Autowired WebApplicationContext context, @Autowired FilterChainProxy security,
            @Autowired RequestLoggingFilter logging) throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(logging, security).build();
        when(sessions.open(any(), any(), any())).thenReturn(UUID.randomUUID());
        when(sessions.isActive(any(), anyLong())).thenReturn(true);
        var mapper = JsonMapper.builder().build();
        var logger = (Logger) LoggerFactory.getLogger("ACCESS");
        var events = new ListAppender<ILoggingEvent>();
        events.start();
        logger.addAppender(events);
        try {
            var signup = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"email":"log@example.com","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Test"}
                            """)).andExpect(status().isCreated()).andReturn().getResponse();
            String id = mapper.readTree(signup.getContentAsString()).path("id").asText();
            var login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"id":"log@example.com","password":"1234"}
                            """)).andExpect(status().isOk()).andReturn().getResponse();
            String token = mapper.readTree(login.getContentAsString()).path("accessToken").asText();
            mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + token))
                    .andExpect(status().isNoContent());
            mvc.perform(post("/api/auth/logout?private=secret").header("Authorization", "Bearer invalid"))
                    .andExpect(status().isUnauthorized());

            mvc.perform(get("/api/chat-rooms/32/messages/search?q=secret"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("""
                            {"id":"log@example.com","password":"wrong"}
                            """)).andExpect(status().isUnauthorized());
            assertThat(events.list).hasSize(6);
            assertThat(events.list.get(3).getMDCPropertyMap()).containsEntry("errorCode", "UNAUTHORIZED");
            assertThat(events.list.get(5).getMDCPropertyMap()).containsEntry("errorCode", "INVALID_CREDENTIALS");
            assertThat(MDC.get("errorCode")).isNull();
            assertThat(events.list).extracting(e -> e.getMDCPropertyMap().get("memberId"))
                    .containsExactly("anonymous", id, id, "anonymous", "anonymous", "anonymous");
            assertThat(events.list).extracting(e -> e.getMDCPropertyMap().get("traceId"))
                    .doesNotContainNull().doesNotHaveDuplicates();
            assertThat(events.list.get(2).getFormattedMessage()).contains("POST /api/auth/logout | 204");
            assertThat(events.list.get(3).getFormattedMessage()).contains("POST /api/auth/logout | 401")
                    .doesNotContain("secret");
            assertThat(events.list.get(4).getFormattedMessage())
                    .contains("GET /api/chat-rooms/{roomId}/messages/search | 401").doesNotContain("secret", "32");
            assertThat(MDC.get("memberId")).isNull();
            assertThat(MDC.get("traceId")).isNull();
        } finally {
            logger.detachAppender(events);
            events.stop();
        }
    }
}
