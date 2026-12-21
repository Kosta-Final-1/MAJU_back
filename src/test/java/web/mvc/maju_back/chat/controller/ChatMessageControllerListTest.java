package web.mvc.maju_back.chat.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatMessageListResponse;
import web.mvc.maju_back.chat.exception.InvalidCursorException;
import web.mvc.maju_back.chat.exception.InvalidMessagePositionException;
import web.mvc.maju_back.chat.service.ChatMessageService;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatMessageControllerListTest {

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
    void getMessagesReturnsItemsWithDefaultSize() throws Exception {
        ChatLastMessageResponse item = new ChatLastMessageResponse(
                "20", "1", "USER", "TEXT", "안녕", null, true, false, null, null);
        when(chatMessageService.getMessages(7L, 1L, null, null, 20))
                .thenReturn(new ChatMessageListResponse(List.of(item), "20", true));

        mvc.perform(get("/api/chat-rooms/{roomId}/messages", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].messageId").value("20"))
                .andExpect(jsonPath("$.items[0].content").value("안녕"))
                .andExpect(jsonPath("$.nextCursor").value("20"))
                .andExpect(jsonPath("$.hasMore").value(true));
    }

    @Test
    void invalidCursorReturns400() throws Exception {
        when(chatMessageService.getMessages(7L, 1L, null, "abc", 20))
                .thenThrow(new InvalidCursorException());

        mvc.perform(get("/api/chat-rooms/{roomId}/messages", 1)
                        .param("cursor", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
    }

    @Test
    void invalidMessagePositionReturns400() throws Exception {
        when(chatMessageService.getMessages(7L, 1L, "999", null, 20))
                .thenThrow(new InvalidMessagePositionException("테스트"));

        mvc.perform(get("/api/chat-rooms/{roomId}/messages", 1)
                        .param("beforeMessageId", "999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_MESSAGE_POSITION"));
    }

    @Test
    void nonNumericSizeReturns400WithoutCallingService() throws Exception {
        mvc.perform(get("/api/chat-rooms/{roomId}/messages", 1)
                        .param("size", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(chatMessageService);
    }
}
