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
import web.mvc.maju_back.chat.dto.ChatMessageContextResponse;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.service.ChatMessageContextService;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatMessageContextControllerTest {

    private final ChatMessageContextService chatMessageContextService = mock(ChatMessageContextService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ChatMessageContextController(chatMessageContextService))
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
    void getContextReturnsItemsWithDefaultBeforeAndAfter() throws Exception {
        ChatLastMessageResponse item = new ChatLastMessageResponse(
                "50", "1", "USER", "TEXT", "안녕", null, true, false, null, null);
        when(chatMessageContextService.getMessageContext(7L, 1L, 50L, 10, 10))
                .thenReturn(new ChatMessageContextResponse("50", List.of(item), true, false));

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/{messageId}/context", 1, 50))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anchorMessageId").value("50"))
                .andExpect(jsonPath("$.items[0].messageId").value("50"))
                .andExpect(jsonPath("$.hasBefore").value(true))
                .andExpect(jsonPath("$.hasAfter").value(false));
    }

    @Test
    void beforeAndAfterArePassedThrough() throws Exception {
        when(chatMessageContextService.getMessageContext(7L, 1L, 50L, 3, 0))
                .thenReturn(new ChatMessageContextResponse("50", List.of(), false, false));

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/{messageId}/context", 1, 50)
                        .param("before", "3")
                        .param("after", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void anchorNotFoundReturns404() throws Exception {
        when(chatMessageContextService.getMessageContext(7L, 1L, 50L, 10, 10))
                .thenThrow(new ChatMessageNotFoundException());

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/{messageId}/context", 1, 50))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_MESSAGE_NOT_FOUND"));
    }

    @Test
    void roomNotFoundReturns404() throws Exception {
        when(chatMessageContextService.getMessageContext(7L, 1L, 50L, 10, 10))
                .thenThrow(new ChatRoomNotFoundException());

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/{messageId}/context", 1, 50))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_NOT_FOUND"));
    }

    @Test
    void nonNumericBeforeReturns400WithoutCallingService() throws Exception {
        mvc.perform(get("/api/chat-rooms/{roomId}/messages/{messageId}/context", 1, 50)
                        .param("before", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verifyNoInteractions(chatMessageContextService);
    }
}