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
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.MessageDeleteNotAllowedException;
import web.mvc.maju_back.chat.service.ChatMessageService;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatMessageControllerDeleteTest {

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
    void deleteReturns204WithoutBody() throws Exception {
        mvc.perform(delete("/api/chat-rooms/{roomId}/messages/{messageId}", 1, 10))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(chatMessageService).deleteMessage(7L, 1L, 10L);
    }

    @Test
    void notAllowedReturns409() throws Exception {
        doThrow(new MessageDeleteNotAllowedException("테스트")).when(chatMessageService).deleteMessage(7L, 1L, 10L);

        mvc.perform(delete("/api/chat-rooms/{roomId}/messages/{messageId}", 1, 10))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MESSAGE_DELETE_NOT_ALLOWED"));
    }

    @Test
    void messageNotFoundReturns404() throws Exception {
        doThrow(new ChatMessageNotFoundException()).when(chatMessageService).deleteMessage(7L, 1L, 10L);

        mvc.perform(delete("/api/chat-rooms/{roomId}/messages/{messageId}", 1, 10))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_MESSAGE_NOT_FOUND"));
    }

    @Test
    void roomNotFoundReturns404() throws Exception {
        doThrow(new ChatRoomNotFoundException()).when(chatMessageService).deleteMessage(7L, 1L, 10L);

        mvc.perform(delete("/api/chat-rooms/{roomId}/messages/{messageId}", 1, 10))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_NOT_FOUND"));
    }

    @Test
    void nonNumericMessageIdReturns400WithoutCallingService() throws Exception {
        mvc.perform(delete("/api/chat-rooms/{roomId}/messages/{messageId}", 1, "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        verifyNoInteractions(chatMessageService);
    }
}
