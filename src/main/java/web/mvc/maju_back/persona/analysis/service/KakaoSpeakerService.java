package web.mvc.maju_back.persona.analysis.service;

import org.springframework.web.multipart.MultipartFile;
import web.mvc.maju_back.persona.analysis.dto.SpeakerListResponse;

public interface KakaoSpeakerService {

    //페르소나 초안을 만드는 중에도 사용 가능함
    SpeakerListResponse listSpeakers(Long memberId, Long personaId, MultipartFile file);
}
