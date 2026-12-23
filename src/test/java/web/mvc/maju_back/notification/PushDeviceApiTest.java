package web.mvc.maju_back.notification;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-push-device",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
@web.mvc.maju_back.auth.MockSignupVerification
class PushDeviceApiTest {

    private static final String FCM_TOKEN = "fcm-token-1";

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
    }

    // 등록하면 204로 답하고, 그 토큰이 로그인한 회원의 기기로 저장된다.
    @Test
    void registersDeviceForLoggedInMember() throws Exception {
        String accessToken = loginToken("owner@example.com");

        register(accessToken, FCM_TOKEN).andExpect(status().isNoContent());

        assertEquals(List.of(memberId("owner@example.com")), ownersOf(FCM_TOKEN));
    }

    // 같은 기기에서 다른 회원이 로그인해 다시 등록하면 행은 하나 그대로이고 주인만 바뀐다.
    @Test
    void reassignsSameTokenToAnotherMember() throws Exception {
        register(loginToken("first@example.com"), FCM_TOKEN).andExpect(status().isNoContent());

        register(loginToken("second@example.com"), FCM_TOKEN).andExpect(status().isNoContent());

        assertEquals(List.of(memberId("second@example.com")), ownersOf(FCM_TOKEN));
    }

    // 토큰이 비어 있으면 저장하지 않고 공통 형식의 400으로 답한다.
    @Test
    void rejectsBlankToken() throws Exception {
        String accessToken = loginToken("owner@example.com");

        register(accessToken, " ")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        assertEquals(0, countDevices());
    }

    // 토큰 칸의 UNIQUE 인덱스 한도에 걸려 500이 나기 전에, 512자를 넘는 토큰은 400으로 막는다.
    @Test
    void rejectsTooLongToken() throws Exception {
        String accessToken = loginToken("owner@example.com");

        register(accessToken, "a".repeat(513))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        assertEquals(0, countDevices());
    }

    // 로그인하지 않은 요청은 누구의 기기인지 알 수 없어서 401로 막는다.
    @Test
    void rejectsRegisterWithoutLogin() throws Exception {
        mvc.perform(post("/api/push-devices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tokenBody(FCM_TOKEN)))
                .andExpect(status().isUnauthorized());

        assertEquals(0, countDevices());
    }

    // 내 기기를 해제하면 204로 답하고 행이 사라진다.
    @Test
    void unregistersOwnDevice() throws Exception {
        String accessToken = loginToken("owner@example.com");
        register(accessToken, FCM_TOKEN).andExpect(status().isNoContent());

        unregister(accessToken, FCM_TOKEN).andExpect(status().isNoContent());

        assertEquals(0, countDevices());
    }

    // 남의 토큰을 해제하려 해도 같은 204로 답해 토큰이 있는지 알려 주지 않고, 남의 기기는 지우지 않는다.
    @Test
    void keepsOtherMembersDeviceOnUnregister() throws Exception {
        register(loginToken("owner@example.com"), FCM_TOKEN).andExpect(status().isNoContent());

        unregister(loginToken("other@example.com"), FCM_TOKEN).andExpect(status().isNoContent());

        assertEquals(List.of(memberId("owner@example.com")), ownersOf(FCM_TOKEN));
    }

    private ResultActions register(String accessToken, String fcmToken) throws Exception {
        return mvc.perform(post("/api/push-devices")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(tokenBody(fcmToken)));
    }

    private ResultActions unregister(String accessToken, String fcmToken) throws Exception {
        return mvc.perform(delete("/api/push-devices/{token}", fcmToken)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken));
    }

    private String tokenBody(String fcmToken) {
        return """
                {"token":"%s"}
                """.formatted(fcmToken);
    }

    private List<Long> ownersOf(String fcmToken) {
        // 테스트 전체가 한 트랜잭션이라, JPA가 아직 DB에 보내지 않은 변경을 먼저 반영해야 SQL로 읽을 수 있다.
        entityManager.flush();
        return jdbc.queryForList("SELECT member_id FROM push_devices WHERE token = ?", Long.class, fcmToken);
    }

    private int countDevices() {
        entityManager.flush();
        return jdbc.queryForObject("SELECT COUNT(*) FROM push_devices", Integer.class);
    }

    private Long memberId(String email) {
        return jdbc.queryForObject("SELECT id FROM members WHERE email = ?", Long.class, email);
    }

    // 회원가입 후 로그인해서 Access Token을 받는다. 다른 API 테스트와 같은 방식이다.
    private String loginToken(String email) throws Exception {
        mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"test1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"tester"}
                                """.formatted(email)))
                .andExpect(status().isCreated());

        String login = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":"%s","password":"test1234"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        return JsonMapper.builder().build().readTree(login).path("accessToken").asText();
    }
}
