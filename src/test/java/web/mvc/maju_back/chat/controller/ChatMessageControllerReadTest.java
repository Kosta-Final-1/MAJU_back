package web.mvc.maju_back.chat.controller;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import web.mvc.maju_back.chat.dto.ChatReadRequest;
import web.mvc.maju_back.chat.dto.ChatReadResponse;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.InvalidReadPositionException;
import web.mvc.maju_back.chat.service.ChatMessageService;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatMessageControllerReadTest {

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
    void markReadReturnsOkWithPosition() throws Exception {
        when(chatMessageService.markRead(eq(7L), eq(1L), any(ChatReadRequest.class)))
                .thenReturn(new ChatReadResponse("1", "10", 3L));

        mvc.perform(patch("/api/chat-rooms/{roomId}/read", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastReadMessageId\":\"10\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatRoomId").value("1"))
                .andExpect(jsonPath("$.lastReadMessageId").value("10"))
                .andExpect(jsonPath("$.unreadCount").value(3));
    }
    @Test
    void invalidReadPositionReturns400() throws Exception {
        when(chatMessageService.markRead(eq(7L), eq(1L), any(ChatReadRequest.class)))
                .thenThrow(new InvalidReadPositionException("테스트"));

        mvc.perform(patch("/api/chat-rooms/{roomId}/read", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastReadMessageId\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_READ_POSITION"))
                .andExpect(jsonPath("$.message").value("읽음 위치가 올바르지 않습니다."))
                .andExpect(jsonPath("$.date").exists());
    }

    @Test
    void roomNotFoundReturns404() throws Exception {
        when(chatMessageService.markRead(eq(7L), eq(1L), any(ChatReadRequest.class)))
                .thenThrow(new ChatRoomNotFoundException());

        mvc.perform(patch("/api/chat-rooms/{roomId}/read", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastReadMessageId\":\"10\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_NOT_FOUND"));
    }

    @Test
    void brokenJsonReturns400WithoutCallingService() throws Exception {
        mvc.perform(patch("/api/chat-rooms/{roomId}/read", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{깨진 JSON"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(chatMessageService);
    }
}
