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
import web.mvc.maju_back.chat.dto.ChatMessageDetailResponse;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.service.ChatMessageService;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatMessageControllerDetailTest {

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
    void getMessageReturnsDetail() throws Exception {
        ChatMessageDetailResponse detail = new ChatMessageDetailResponse(
                "10", "1", "PERSONA", "TEXT", "안녕", null, true, false, null, null, List.of());
        when(chatMessageService.getMessage(7L, 1L, 10L)).thenReturn(detail);

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/{messageId}", 1, 10))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value("10"))
                .andExpect(jsonPath("$.senderType").value("PERSONA"))
                .andExpect(jsonPath("$.candidates").isEmpty());
    }

    @Test
    void notAiMessageReturns409() throws Exception {
        when(chatMessageService.getMessage(7L, 1L, 10L))
                .thenThrow(new NotAiMessageException("테스트"));

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/{messageId}", 1, 10))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_AI_MESSAGE"));
    }

    @Test
    void messageNotFoundReturns404() throws Exception {
        when(chatMessageService.getMessage(7L, 1L, 10L))
                .thenThrow(new ChatMessageNotFoundException());

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/{messageId}", 1, 10))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_MESSAGE_NOT_FOUND"));
    }

    @Test
    void roomNotFoundReturns404() throws Exception {
        when(chatMessageService.getMessage(7L, 1L, 10L))
                .thenThrow(new ChatRoomNotFoundException());

        mvc.perform(get("/api/chat-rooms/{roomId}/messages/{messageId}", 1, 10))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_NOT_FOUND"));
    }
}
