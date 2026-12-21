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
import web.mvc.maju_back.chat.dto.ChatMessageRetryResponse;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.MessageNotRetryableException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.service.ChatMessageRetryService;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatMessageRetryControllerTest {

    private final ChatMessageRetryService chatMessageRetryService = mock(ChatMessageRetryService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ChatMessageRetryController(chatMessageRetryService))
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
    void retryReturnsAssistantMessage() throws Exception {
        ChatLastMessageResponse reply = new ChatLastMessageResponse(
                "11", "1", "PERSONA", "TEXT", "새 답변", null, true, false, null, null);
        when(chatMessageRetryService.retry(7L, 1L, 11L)).thenReturn(new ChatMessageRetryResponse(reply));

        mvc.perform(post("/api/chat-rooms/{roomId}/messages/{messageId}/retry", 1, 11))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assistantMessage.messageId").value("11"))
                .andExpect(jsonPath("$.assistantMessage.content").value("새 답변"));
    }

    @Test
    void notRetryableReturns409() throws Exception {
        when(chatMessageRetryService.retry(7L, 1L, 11L))
                .thenThrow(new MessageNotRetryableException("안 됨"));

        mvc.perform(post("/api/chat-rooms/{roomId}/messages/{messageId}/retry", 1, 11))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MESSAGE_NOT_RETRYABLE"));
    }

    @Test
    void notAiMessageReturns409() throws Exception {
        when(chatMessageRetryService.retry(7L, 1L, 10L))
                .thenThrow(new NotAiMessageException("답변 아님"));

        mvc.perform(post("/api/chat-rooms/{roomId}/messages/{messageId}/retry", 1, 10))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_AI_MESSAGE"));
    }

    @Test
    void messageNotFoundReturns404() throws Exception {
        when(chatMessageRetryService.retry(7L, 1L, 11L))
                .thenThrow(new ChatMessageNotFoundException());

        mvc.perform(post("/api/chat-rooms/{roomId}/messages/{messageId}/retry", 1, 11))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_MESSAGE_NOT_FOUND"));
    }

    @Test
    void roomNotFoundReturns404() throws Exception {
        when(chatMessageRetryService.retry(7L, 1L, 11L))
                .thenThrow(new ChatRoomNotFoundException());

        mvc.perform(post("/api/chat-rooms/{roomId}/messages/{messageId}/retry", 1, 11))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_NOT_FOUND"));
    }
}
