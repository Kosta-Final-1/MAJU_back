package web.mvc.maju_back.memory.service;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.memory.dto.MyMemoryCreateRequest;
import web.mvc.maju_back.memory.repository.ExactMemoryRepository;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class) //스프링 없이 서비스만
@Slf4j
class MemoryServiceTest {

    @Mock
    private MemberRepository memberRepository;
    @Mock
    private MemoryInfoRepository memoryInfoRepository;
    @Mock
    private ExactMemoryRepository exactMemoryRepository;
    @InjectMocks
    private MemoryServiceImpl memoryService;

    @Test
    @DisplayName("정확한 날짜의 기억 작성")
    void createMyMemory() {
        //회원 조회 결과를 정해주기
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(any(), any()))
                .thenReturn(Optional.of(mock(Member.class)));
        //personaId, title, year, yearApprox, month, season, day, categories, content
        var request = new MyMemoryCreateRequest(null, "결혼기념일", 2026, null, 3, null, 1, null, null);

        var response = memoryService.createMyMemory(1L, request);

        log.info("response = {}", response); //가짜 저장이라 번호는 null
        verify(exactMemoryRepository).save(any()); //exact에 저장했는지 확인
    }
}