package web.mvc.maju_back.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:session-outage",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@web.mvc.maju_back.auth.MockSignupVerification
class SessionOutageTest {

    // TCP 연결은 허용하되 Redis 응답을 주지 않아 실제 Lettuce 타임아웃을 유도합니다.
    private static ServerSocket silentServer;
    private MockMvc mvc;

    @DynamicPropertySource
    static void redisEndpoint(DynamicPropertyRegistry properties) throws IOException {
        silentServer = new ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"));
        properties.add("spring.data.redis.host", () -> "127.0.0.1");
        properties.add("spring.data.redis.port", silentServer::getLocalPort);
        properties.add("spring.data.redis.timeout", () -> "500ms");
        properties.add("spring.data.redis.connect-timeout", () -> "500ms");
    }

    @AfterAll
    static void closeServer() throws IOException {
        if (silentServer != null) {
            silentServer.close();
        }
    }

    @BeforeEach
    void setUp(@Autowired WebApplicationContext context, @Autowired FilterChainProxy security) {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(
                context.getBean(web.mvc.maju_back.common.logging.filter.RequestLoggingFilter.class), security).build();
    }

    @Test
    void validTokenReturns503ButInvalidTokenStillReturns401(@Autowired JwtEncoder encoder) throws Exception {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("maju-back").subject("1")
                .issuedAt(now).expiresAt(now.plusSeconds(60)).claim("sid", UUID.randomUUID().toString()).build();
        String token = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();

        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(jsonPath("$.code").value("AUTH_SESSION_STORE_UNAVAILABLE"));
        mvc.perform(post("/api/auth/logout").header(HttpHeaders.AUTHORIZATION, "Bearer bad.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginReturns503WhenRedisIsUnavailable() throws Exception {
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"outage@example.com","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Test"}
                """)).andExpect(status().isCreated());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                {"id":"outage@example.com","password":"1234"}
                """)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AUTH_SESSION_STORE_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value("로그인에 실패했습니다. 잠시 후 다시 로그인해 주세요."))
                .andExpect(jsonPath("$.accessToken").doesNotExist());
    }
}
