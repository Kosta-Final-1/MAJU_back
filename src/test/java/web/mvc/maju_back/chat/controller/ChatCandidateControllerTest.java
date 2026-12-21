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
import web.mvc.maju_back.chat.dto.ChatCandidateListResponse;
import web.mvc.maju_back.chat.dto.ChatCandidateResponse;
import web.mvc.maju_back.chat.exception.LlmOutputInvalidException;
import web.mvc.maju_back.chat.exception.NotLastAiMessageException;
import web.mvc.maju_back.chat.service.ChatCandidateService;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatCandidateControllerTest {

    private static final String PATH = "/api/chat-rooms/{roomId}/messages/{messageId}/regenerate";

    private static final String FEEDBACK_PATH = "/api/chat-rooms/{roomId}/messages/{messageId}/feedback";

    private final ChatCandidateService chatCandidateService = mock(ChatCandidateService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ChatCandidateController(chatCandidateService))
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
    void regenerateReturnsCandidates() throws Exception {
        when(chatCandidateService.regenerate(7L, 1L, 11L, 3)).thenReturn(new ChatCandidateListResponse("11", List.of(
                new ChatCandidateResponse("501", "11", "새 답변", "이유", Instant.now()))));

        mvc.perform(post(PATH, 1, 11).contentType(MediaType.APPLICATION_JSON).content("{\"candidateCount\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalMessageId").value("11"))
                .andExpect(jsonPath("$.candidates[0].candidateId").value("501"))
                .andExpect(jsonPath("$.candidates[0].content").value("새 답변"));
    }

    @Test
    void missingBodyUsesDefaultCount() throws Exception {
        mvc.perform(post(PATH, 1, 11)).andExpect(status().isOk());

        verify(chatCandidateService).regenerate(7L, 1L, 11L, 1);
    }

    @Test
    void tooManyCandidatesReturns400() throws Exception {
        mvc.perform(post(PATH, 1, 11).contentType(MediaType.APPLICATION_JSON).content("{\"candidateCount\":4}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void feedbackUsesDefaultCount() throws Exception {
        mvc.perform(post(FEEDBACK_PATH, 1, 11).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"더 다정하게\"}"))
                .andExpect(status().isOk());

        verify(chatCandidateService).reviseByFeedback(7L, 1L, 11L, "더 다정하게", 1);
    }

    @Test
    void blankFeedbackReturns400() throws Exception {
        mvc.perform(post(FEEDBACK_PATH, 1, 11).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void notLastAiMessageReturns409() throws Exception {
        when(chatCandidateService.regenerate(7L, 1L, 11L, 1)).thenThrow(new NotLastAiMessageException("안 됨"));

        mvc.perform(post(PATH, 1, 11))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_LAST_AI_MESSAGE"));
    }

    @Test
    void invalidLlmOutputReturns502() throws Exception {
        when(chatCandidateService.regenerate(7L, 1L, 11L, 1)).thenThrow(new LlmOutputInvalidException("실패"));

        mvc.perform(post(PATH, 1, 11))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("LLM_OUTPUT_INVALID"));
    }
}
