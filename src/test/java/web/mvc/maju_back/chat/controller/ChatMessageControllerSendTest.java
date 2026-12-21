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
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatMessageSendRequest;
import web.mvc.maju_back.chat.dto.ChatMessageSendResponse;
import web.mvc.maju_back.chat.exception.ChatRoomInactiveException;
import web.mvc.maju_back.chat.exception.InvalidMessageRequestException;
import web.mvc.maju_back.chat.service.ChatMessageService;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatMessageControllerSendTest {

    private static final String BODY = """
            {"clientRequestId":"11111111-1111-1111-1111-111111111111","messageType":"TEXT","content":"안녕"}
            """;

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

    private ChatMessageSendRequest request() {
        return new ChatMessageSendRequest("11111111-1111-1111-1111-111111111111", "TEXT", "안녕");
    }

    @Test
    void sendReturns201WithBothMessages() throws Exception {
        ChatLastMessageResponse user = new ChatLastMessageResponse(
                "1", "1", "USER", "TEXT", "안녕", null, true, false, null, null);
        ChatLastMessageResponse persona = new ChatLastMessageResponse(
                "2", "1", "PERSONA", "TEXT", "반가워요", null, true, false, null, null);
        when(chatMessageService.sendMessage(7L, 1L, request()))
                .thenReturn(new ChatMessageSendResponse(user, persona));

        mvc.perform(post("/api/chat-rooms/{roomId}/messages", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userMessage.content").value("안녕"))
                .andExpect(jsonPath("$.assistantMessage.senderType").value("PERSONA"))
                .andExpect(jsonPath("$.assistantMessage.content").value("반가워요"));
    }

    @Test
    void invalidRequestReturns400() throws Exception {
        when(chatMessageService.sendMessage(7L, 1L, request()))
                .thenThrow(new InvalidMessageRequestException("테스트"));

        mvc.perform(post("/api/chat-rooms/{roomId}/messages", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void inactiveRoomReturns409() throws Exception {
        when(chatMessageService.sendMessage(7L, 1L, request()))
                .thenThrow(new ChatRoomInactiveException("테스트"));

        mvc.perform(post("/api/chat-rooms/{roomId}/messages", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_INACTIVE"));
    }

    @Test
    void brokenJsonReturns400WithoutCallingService() throws Exception {
        mvc.perform(post("/api/chat-rooms/{roomId}/messages", 1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{깨진"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(chatMessageService);
    }
}
