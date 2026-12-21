package web.mvc.maju_back.memory.controller;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import web.mvc.maju_back.memory.service.MemoryService;
import static org.mockito.Mockito.verify;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@Slf4j
public class MemoryControllerTest {

    @Mock //가짜 서비스
    private MemoryService memoryService;
    @InjectMocks
    private MemoryController memoryController;

    @Test
    @DisplayName("기억 작성 응답은 201")
    void createMyMemory() {
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn("1"); //getSubject()를 호출하면, 1을 반환해주라는 의미

        //service 자리는 가짜이므로 null로 넣기
        var response = memoryController.createMyMemory(jwt, null);

        log.info("status = {}", response.getStatusCode());
        verify(memoryService).createMyMemory(1L, null); //서비스를 호출했는지 확인
    }

    //verify: 가짜가 실제로 불렸는지 확인
}
