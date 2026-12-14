package web.mvc.maju_back.memory.service;

import web.mvc.maju_back.memory.dto.MemoryDetailResponse;
import web.mvc.maju_back.memory.dto.MemorySummaryResponse;
import web.mvc.maju_back.memory.dto.MemoryUpdateRequest;
import web.mvc.maju_back.memory.dto.MemoryUpdateResponse;
import web.mvc.maju_back.memory.dto.MyMemoryCreateRequest;
import web.mvc.maju_back.memory.dto.MyMemoryCreateResponse;
import web.mvc.maju_back.memory.dto.PersonaMemoryCreateRequest;
import web.mvc.maju_back.memory.dto.PersonaMemoryCreateResponse;

import java.util.List;

public interface MemoryService {
    //인터페이스 내부에 선언된 메서드는 자동으로 public abstract가 붙는다
    //1. 나의 기억 작성
    MyMemoryCreateResponse createMyMemory(Long MemberId, MyMemoryCreateRequest myMemoryCreateRequest);

    //2. 페르소나 기억 작성
    PersonaMemoryCreateResponse createPersonaMemory(Long memberId, Long personaId,
                                                    PersonaMemoryCreateRequest personaMemoryCreateRequest);
    //3. 기억 삭제 (나에 대한 기억, 페르소나에 대한 기억 공통)
    void deleteMemory(Long memberId, Long memoryId);

    //4. 기억 수정 (나에 대한 기억, 페르소나에 대한 기억 공통)
    MemoryUpdateResponse updateMemory(Long memberId, Long memoryId, MemoryUpdateRequest memoryUpdateRequest);

    //5. 기억 상세 조회 (나에 대한 기억, 페르소나에 대한 기억 공통)
    MemoryDetailResponse getMemory(Long memberId, Long memoryId);

    //6. 나에 대한 기억 목록 조회
    List<MemorySummaryResponse> getMyMemories(Long memberId);

    //7. 페르소나에 대한 기억 목록 조회
    List<MemorySummaryResponse> getPersonaMemories(Long memberId, Long personaId);
}
