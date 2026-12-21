package web.mvc.maju_back.chat.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import web.mvc.maju_back.chat.dto.ChatRoomCreateResponse;
import web.mvc.maju_back.chat.service.ChatRoomService;
import web.mvc.maju_back.image.controller.ImageExceptionHandler;

class ChatRoomControllerTest {

    private final ChatRoomService chatRoomService = mock(ChatRoomService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ChatRoomController(chatRoomService))
            .setControllerAdvice(new ImageExceptionHandler(), new ChatExceptionHandler())
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .build();

    @ParameterizedTest
    @ValueSource(strings = {"abc", "9223372036854775808"})
    void invalidPersonaIdReturnsCommonApiError(String personaId) throws Exception {
        mvc.perform(post("/api/personas/{personaId}/chat-rooms", personaId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value("요청 내용을 확인해 주세요."))
                .andExpect(jsonPath("$.date").exists());
        verifyNoInteractions(chatRoomService);
    }

    @ParameterizedTest
    @CsvSource({"true, 201", "false, 200"})
    void numericPersonaIdPreservesCreationAndReuseResponses(boolean created, int expectedStatus) throws Exception {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "HS256").subject("7").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
        try {
            when(chatRoomService.create(7L, 42L))
                    .thenReturn(new ChatRoomCreateResponse("10", "42", created));

            mvc.perform(post("/api/personas/{personaId}/chat-rooms", 42))
                    .andExpect(status().is(expectedStatus))
                    .andExpect(jsonPath("$.chatRoomId").value("10"))
                    .andExpect(jsonPath("$.personaId").value("42"))
                    .andExpect(jsonPath("$.created").value(created));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
