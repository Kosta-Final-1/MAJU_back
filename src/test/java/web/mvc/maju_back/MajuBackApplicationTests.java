package web.mvc.maju_back;

import static org.hamcrest.Matchers.endsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-auditing",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
class MajuBackApplicationTests {

    @TempDir
    static Path profileImageDirectory;

    @DynamicPropertySource
    static void configureProfileImageStorage(DynamicPropertyRegistry registry) {
        registry.add("app.storage.profile-image.directory", () -> profileImageDirectory.toString());
    }

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Test
    void authenticatesMemberAndIssuesThirtyMinuteJwt() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        var mapper = JsonMapper.builder().build();

        String signup = mvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"login@example.com","password":"1234","nickname":"Test","timezone":"Asia/Seoul"}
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
                        {"email":"logout@example.com","password":"1234","nickname":"Test","timezone":"Asia/Seoul"}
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
                        {"email":"%s","password":"1234","nickname":"Test","timezone":"Asia/Seoul"}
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
        assertEquals(MemberStatus.WITHDRAWN, member.getStatus());
        assertNotNull(member.getDeletedAt());
    }

    @Test
    void memberInfoUsesTheAuthenticatedMemberAndOmitsCredentials() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        String signup = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"info@example.com","password":"1234","nickname":"Test","timezone":"Asia/Seoul"}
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
                .andExpect(jsonPath("$.profileImageKey").hasJsonPath())
                .andExpect(jsonPath("$.timezone").value("Asia/Seoul"))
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
    void memberCanUpdateNicknameAndTimezoneIndependently() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"update@example.com","password":"1234","nickname":"Before","timezone":"Asia/Seoul"}
                        """))
                .andExpect(status().isCreated());
        String authorization = "Bearer " + loginForSessionTest(mvc, "update@example.com");

        mvc.perform(patch("/api/members/me").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"After\"}"))
                .andExpect(status().isUnauthorized());

        mvc.perform(patch("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nickname\":\"After\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("After"))
                .andExpect(jsonPath("$.timezone").value("Asia/Seoul"));

        mvc.perform(patch("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"timezone\":\"America/New_York\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("After"))
                .andExpect(jsonPath("$.timezone").value("America/New_York"))
                .andExpect(jsonPath("$.updatedAt").value(endsWith("+09:00")));

        for (String invalidBody : List.of(
                "{}", "{\"nickname\":null}", "{\"nickname\":1234}", "{\"nickname\":\"abc\"}",
                "{\"timezone\":\"Bad/Timezone\"}", "{\"nickname\":\"Oops\",\"role\":\"ADMIN\"}"
        )) {
            mvc.perform(patch("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization)
                            .contentType(MediaType.APPLICATION_JSON).content(invalidBody))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }

        entityManager.clear();
        mvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("After"))
                .andExpect(jsonPath("$.timezone").value("America/New_York"))
                .andExpect(jsonPath("$.email").value("update@example.com"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    @Test
    void memberCanUploadReplaceAndReadOwnProfileImage() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"image@example.com","password":"1234","nickname":"Test","timezone":"Asia/Seoul"}
                        """))
                .andExpect(status().isCreated());
        String authorization = "Bearer " + loginForSessionTest(mvc, "image@example.com");
        String path = "/api/members/me/profile-image";

        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isNotFound());

        var output = new ByteArrayOutputStream();
        var pixels = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        assertTrue(ImageIO.write(pixels, "png", output));
        var firstFile = new MockMultipartFile("file", "first.png", "image/png", output.toByteArray());
        mvc.perform(multipart(HttpMethod.PUT, path).file(firstFile))
                .andExpect(status().isUnauthorized());

        var mapper = JsonMapper.builder().build();
        String firstResponse = mvc.perform(multipart(HttpMethod.PUT, path).file(firstFile)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.updatedAt").value(endsWith("+09:00")))
                .andReturn().getResponse().getContentAsString();
        String firstKey = mapper.readTree(firstResponse).path("profileImageKey").asText();

        var invalid = new MockMultipartFile("file", "invalid.png", "image/png", new byte[] {1, 2, 3});
        mvc.perform(multipart(HttpMethod.PUT, path).file(invalid)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PROFILE_IMAGE"));

        output.reset();
        pixels.setRGB(0, 0, 0xFF0000);
        assertTrue(ImageIO.write(pixels, "jpeg", output));
        var secondFile = new MockMultipartFile("file", "second.jpeg", "image/jpeg", output.toByteArray());
        String secondResponse = mvc.perform(multipart(HttpMethod.PUT, path).file(secondFile)
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String secondKey = mapper.readTree(secondResponse).path("profileImageKey").asText();
        assertTrue(firstKey.endsWith(".png"));
        assertTrue(secondKey.endsWith(".png"));
        assertNotEquals(firstKey, secondKey);

        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_PNG));
        mvc.perform(get("/api/members/me").header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(jsonPath("$.profileImageKey").value(secondKey));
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
        Member member = new Member("audit@example.com", "test-hash", "감사테스트", "Asia/Seoul");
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
