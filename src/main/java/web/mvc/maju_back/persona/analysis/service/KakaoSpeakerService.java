package web.mvc.maju_back.persona.analysis.service;

import org.springframework.web.multipart.MultipartFile;
import web.mvc.maju_back.persona.analysis.dto.SpeakerListResponse;

public interface KakaoSpeakerService {

    //파일은 저장하지 않고 화자 이름과 메시지 수만 돌려주는 메서드
    //페르소나 초안을 만드는 중에도 사용 가능함
    SpeakerListResponse listSpeakers(Long memberId, Long personaId, MultipartFile file);
}
