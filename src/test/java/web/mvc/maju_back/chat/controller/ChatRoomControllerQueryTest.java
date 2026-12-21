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
import web.mvc.maju_back.chat.dto.ChatRoomDetailResponse;
import web.mvc.maju_back.chat.dto.ChatRoomListResponse;
import web.mvc.maju_back.chat.dto.ChatRoomPersonaResponse;
import web.mvc.maju_back.chat.dto.ChatRoomSummaryResponse;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.InvalidCursorException;
import web.mvc.maju_back.chat.service.ChatRoomService;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ChatRoomControllerQueryTest {

    private final ChatRoomService chatRoomService = mock(ChatRoomService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ChatRoomController(chatRoomService))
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
    void getChatRoomsReturnsItemsWithDefaultSize() throws Exception {
        ChatRoomSummaryResponse item = new ChatRoomSummaryResponse(
                "1", "5", "ACTIVE", "9", null, 3L, Instant.parse("2026-12-18T00:00:00Z"));
        when(chatRoomService.getRooms(7L, null, 20))
                .thenReturn(new ChatRoomListResponse(List.of(item), "next", true));

        mvc.perform(get("/api/chat-rooms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].chatRoomId").value("1"))
                .andExpect(jsonPath("$.items[0].lastReadMessageId").value("9"))
                .andExpect(jsonPath("$.items[0].unreadCount").value(3))
                .andExpect(jsonPath("$.nextCursor").value("next"))
                .andExpect(jsonPath("$.hasMore").value(true));
    }

    @Test
    void getChatRoomsPassesCursorAndSizeThrough() throws Exception {
        when(chatRoomService.getRooms(7L, "abc_1", 5))
                .thenReturn(new ChatRoomListResponse(List.of(), null, false));

        mvc.perform(get("/api/chat-rooms").param("cursor", "abc_1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void invalidCursorReturns400() throws Exception {
        when(chatRoomService.getRooms(7L, "bad", 20)).thenThrow(new InvalidCursorException());

        mvc.perform(get("/api/chat-rooms").param("cursor", "bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
    }

    @Test
    void nonNumericSizeReturns400WithoutCallingService() throws Exception {
        mvc.perform(get("/api/chat-rooms").param("size", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(chatRoomService);
    }

    @Test
    void getChatRoomReturnsDetail() throws Exception {
        ChatRoomDetailResponse detail = new ChatRoomDetailResponse(
                "1", new ChatRoomPersonaResponse("5", "테스트 페르소나", "ACTIVE", null), "ACTIVE", "9",
                Instant.parse("2026-12-18T00:00:00Z"), null);
        when(chatRoomService.getRoom(7L, 1L)).thenReturn(detail);

        mvc.perform(get("/api/chat-rooms/{roomId}", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatRoomId").value("1"))
                .andExpect(jsonPath("$.persona.name").value("테스트 페르소나"))
                .andExpect(jsonPath("$.lastReadMessageId").value("9"));
    }

    @Test
    void roomNotFoundReturns404() throws Exception {
        when(chatRoomService.getRoom(7L, 1L)).thenThrow(new ChatRoomNotFoundException());

        mvc.perform(get("/api/chat-rooms/{roomId}", 1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT_ROOM_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "9223372036854775808"})
    void invalidRoomIdReturns400WithoutCallingService(String roomId) throws Exception {
        mvc.perform(get("/api/chat-rooms/{roomId}", roomId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        verifyNoInteractions(chatRoomService);
    }
}
