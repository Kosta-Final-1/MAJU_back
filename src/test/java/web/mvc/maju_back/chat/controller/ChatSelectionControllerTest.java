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
import web.mvc.maju_back.chat.exception.CandidateMismatchException;
import web.mvc.maju_back.chat.service.ChatSelectionService;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatSelectionControllerTest {

    private static final String PATH = "/api/chat-rooms/{roomId}/messages/{messageId}/selection";

    private final ChatSelectionService chatSelectionService = mock(ChatSelectionService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ChatSelectionController(chatSelectionService))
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
    void nullCandidateIdRestoresOriginal() throws Exception {
        mvc.perform(patch(PATH, 1, 11).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":null}"))
                .andExpect(status().isOk());

        verify(chatSelectionService).select(7L, 1L, 11L, null, null);
    }

    @Test
    void missingCandidateIdReturns400() throws Exception {
        mvc.perform(patch(PATH, 1, 11).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void selectingWithoutReasonReturns400() throws Exception {
        mvc.perform(patch(PATH, 1, 11).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":\"501\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void candidateMismatchReturns409() throws Exception {
        when(chatSelectionService.select(7L, 1L, 11L, 501L, "더 좋아요"))
                .thenThrow(new CandidateMismatchException("다른 원본의 후보"));

        mvc.perform(patch(PATH, 1, 11).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"candidateId\":\"501\",\"selectionReason\":\"더 좋아요\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANDIDATE_MISMATCH"));
    }
}
