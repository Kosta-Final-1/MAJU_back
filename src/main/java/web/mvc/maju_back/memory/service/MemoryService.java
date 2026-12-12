package web.mvc.maju_back.memory.service;

import web.mvc.maju_back.memory.dto.MyMemoryCreateRequest;
import web.mvc.maju_back.memory.dto.MyMemoryCreateResponse;
import web.mvc.maju_back.memory.dto.PersonaMemoryCreateRequest;
import web.mvc.maju_back.memory.dto.PersonaMemoryCreateResponse;

public interface MemoryService {
    //인터페이스 내부에 선언된 메서드는 자동으로 public abstract가 붙는다

    //1. 나의 기억 작성
    MyMemoryCreateResponse createMyMemory(Long MemberId, MyMemoryCreateRequest myMemoryCreateRequest);

    //2. 페르소나 기억 작성
    PersonaMemoryCreateResponse createPersonaMemory(Long memberId, Long personaId,
                                                    PersonaMemoryCreateRequest personaMemoryCreateRequest);
}