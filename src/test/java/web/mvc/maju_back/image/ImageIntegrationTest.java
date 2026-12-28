package web.mvc.maju_back.image;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.image.repository.ImageRepository;
import web.mvc.maju_back.image.storage.ImageStorage;
import web.mvc.maju_back.image.storage.LocalImageStorage;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-image",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.data.redis.database=1",
        "app.storage.image.type=local",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
@web.mvc.maju_back.auth.MockSignupVerification
class ImageIntegrationTest {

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
    private LoginSessionService loginSessionService;

    @Autowired
    private WebApplicationContext webContext;

    @Autowired
    private FilterChainProxy securityFilterChain;

    @MockitoSpyBean
    private LocalImageStorage imageStorage;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void imageCanBeCreatedReadAndReplacedIndependentlyOfMember() throws Exception {
        String ownerEmail = "image-" + UUID.randomUUID() + "@example.com";
        String otherEmail = "image-" + UUID.randomUUID() + "@example.com";

        try {
            verifyImageLifecycle(ownerEmail, otherEmail);
        } finally {
            transactionTemplate.executeWithoutResult(transaction -> {
                jdbcTemplate.queryForList("SELECT id FROM public.members WHERE email IN (?, ?)",
                        Long.class, ownerEmail, otherEmail)
                        .forEach(memberId -> {
                            jdbcTemplate.update("DELETE FROM public.images WHERE storage_path LIKE ?",
                                    ImageStorage.memberPrefix(memberId) + "%");
                            loginSessionService.revokeAll(memberId, Instant.now());
                        });
                jdbcTemplate.update("DELETE FROM public.members WHERE email IN (?, ?)", ownerEmail, otherEmail);
            });
        }
    }

    private void verifyImageLifecycle(String ownerEmail, String otherEmail) throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(webContext).addFilters(securityFilterChain).build();
        mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Test"}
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
                        {"email":"%s","password":"1234","verificationToken":"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa","nickname":"Test"}
                        """.formatted(otherEmail)))
                .andExpect(status().isCreated());
        String otherAuthorization = "Bearer " + loginForSessionTest(mvc, otherEmail);
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, otherAuthorization))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
        mvc.perform(multipart(HttpMethod.PUT, path).file(firstFile)
                        .header(HttpHeaders.AUTHORIZATION, otherAuthorization))
                .andExpect(status().isNotFound());

        String thumbnailPath = path + "/thumbnail";
        Path firstThumbnail = imageDirectory.resolve(ImageStorage.thumbnailKey(firstKey));
        mvc.perform(get(thumbnailPath)).andExpect(status().isUnauthorized());
        mvc.perform(get(thumbnailPath).header(HttpHeaders.AUTHORIZATION, otherAuthorization))
                .andExpect(status().isNotFound());
        assertFalse(Files.exists(firstThumbnail));
        mvc.perform(get(thumbnailPath).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG));
        // 두 번째부터는 저장해 둔 작은 이미지를 그대로 준다.
        mvc.perform(get(thumbnailPath).header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(content().bytes(Files.readAllBytes(firstThumbnail)));
        verify(imageStorage, times(1)).storeThumbnail(eq(firstKey), any());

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
        assertFalse(Files.exists(firstThumbnail));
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
}
