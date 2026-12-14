package web.mvc.maju_back.memory.controller;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import web.mvc.maju_back.memory.service.MemoryService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@Slf4j
public class MemoryManageControllerTest {

    @Mock //가짜 서비스
    private MemoryService memoryService;
    @InjectMocks
    private MemoryController memoryController;

    @Test
    @DisplayName("나의 기억 목록 응답은 200")
    void getMyMemories() {
        var response = memoryController.getMyMemories(jwt());

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(memoryService).getMyMemories(1L);
    }

    @Test
    @DisplayName("페르소나의 기억 목록 응답은 200")
    void getPersonaMemories() {
        var response = memoryController.getPersonaMemories(jwt(), 3L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(memoryService).getPersonaMemories(1L, 3L);
    }

    @Test
    @DisplayName("기억 상세 조회 응답은 200")
    void getMemory() {
        var response = memoryController.getMemory(jwt(), 10L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(memoryService).getMemory(1L, 10L);
    }

    @Test
    @DisplayName("기억 수정 응답은 200")
    void updateMemory() {
        var response = memoryController.updateMemory(jwt(), 10L, null);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(memoryService).updateMemory(1L, 10L, null);
    }

    @Test
    @DisplayName("기억 삭제 응답은 204")
    void deleteMemory() {
        var response = memoryController.deleteMemory(jwt(), 10L);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(memoryService).deleteMemory(1L, 10L);
    }

    //로그인한 1번 회원의 토큰
    private Jwt jwt() {
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn("1");
        return jwt;
    }
}
