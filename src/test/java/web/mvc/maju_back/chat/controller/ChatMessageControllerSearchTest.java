package web.mvc.maju_back.chat.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import web.mvc.maju_back.chat.dto.ChatMessageSearchItem;
import web.mvc.maju_back.chat.dto.ChatMessageSearchResponse;
import web.mvc.maju_back.chat.exception.InvalidQueryException;
import web.mvc.maju_back.chat.service.ChatMessageService;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatMessageControllerSearchTest {

    private final ChatMessageService chatMessageService = mock(ChatMessageService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ChatMessageController(chatMessageService))
            .setControllerAdvice(new ChatExceptionHandler())
            .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
            .build();

    @BeforeEach
    void login() {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "HS256").subject("7").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void searchReturnsItemsWithDefaultSize() throws Exception {
        when(chatMessageService.searchMessages(7L, 1L, "바다", null, 20))
                .thenReturn(new ChatMessageSearchResponse(
                        List.of(new ChatMessageSearchItem("30", "바다 노을")), "20", true));

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/search", 1)
                        .param("keyword", "바다"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].messageId").value("30"))
                .andExpect(jsonPath("$.items[0].content").value("바다 노을"))
                .andExpect(jsonPath("$.nextCursor").value("20"))
                .andExpect(jsonPath("$.hasMore").value(true));
    }
    @Test
    void invalidQueryReturns400() throws Exception {
        when(chatMessageService.searchMessages(7L, 1L, "바다", null, 20))
                .thenThrow(new InvalidQueryException("테스트"));

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/search", 1)
                        .param("keyword", "바다"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"))
                .andExpect(jsonPath("$.message").value("검색어가 올바르지 않습니다."));
    }

    @Test
    void missingKeywordIsPassedAsNullSoServiceDecides() throws Exception {
        when(chatMessageService.searchMessages(7L, 1L, null, null, 20))
                .thenThrow(new InvalidQueryException("테스트"));

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/search", 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_QUERY"));
    }

    @Test
    void cursorAndSizeArePassedThrough() throws Exception {
        when(chatMessageService.searchMessages(7L, 1L, "바다", "20", 5))
                .thenReturn(new ChatMessageSearchResponse(List.of(), null, false));

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/search", 1)
                        .param("keyword", "바다")
                        .param("cursor", "20")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "9223372036854775808"})
    void invalidRoomIdReturns400WithoutCallingService(String roomId) throws Exception {
        mvc.perform(get("/api/chat-rooms/{roomId}/messages/search", roomId)
                        .param("keyword", "바다"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(chatMessageService);
    }
}
