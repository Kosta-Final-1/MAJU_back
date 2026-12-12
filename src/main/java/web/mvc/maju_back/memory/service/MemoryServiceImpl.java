package web.mvc.maju_back.memory.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.memory.dto.MyMemoryCreateRequest;
import web.mvc.maju_back.memory.dto.MyMemoryCreateResponse;
import web.mvc.maju_back.memory.repository.ApproxMemoryRepository;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;

@Service
@RequiredArgsConstructor
public class MemoryServiceImpl implements MemoryService {
    private final ApproxMemoryRepository approxMemoryRepository;
    private final MemoryInfoRepository memoryInfoRepository;

    /**
     * 기억일 생성 메서드 입니다.
     * 사용자가 연,월,일을 모두 입력하지 않았을 경우 이 메서드를 통해 저장됩니다.
     */
    @Transactional
    public MyMemoryCreateResponse createMemoryDate(MyMemoryCreateRequest approxMemoryCreateRequest){

        //1. 존재하는 페르소나인지 확인하기
        //2. 요청한 사용자가 갖고 있는 페르소나인지 확인하기
        //3. 필요한 값을 모두 가지고 들어왔는지 확인하기

        return null;

    }

}
