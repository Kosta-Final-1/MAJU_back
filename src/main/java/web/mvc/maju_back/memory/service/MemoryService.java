package web.mvc.maju_back.memory.service;

import web.mvc.maju_back.memory.dto.MyMemoryCreateRequest;
import web.mvc.maju_back.memory.dto.MyMemoryCreateResponse;

public interface MemoryService {
    //인터페이스 내부에 선언된 메서드는 자동으로 public abstract가 붙는다

    //1.기억 생성(연, 월, 일을 모두 입력하지 않았을 경우 => memory_info 테이블 content에 들어간다)
    MyMemoryCreateResponse createMemoryDate(MyMemoryCreateRequest approxMemoryCreateRequest);
}