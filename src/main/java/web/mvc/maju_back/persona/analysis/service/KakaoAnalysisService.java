package web.mvc.maju_back.persona.analysis.service;

import org.springframework.web.multipart.MultipartFile;
import web.mvc.maju_back.persona.analysis.dto.AnalysisJobResponse;

public interface KakaoAnalysisService {

    //카카오톡 txt 파일에 담긴 말투 분석 요청
    AnalysisJobResponse requestAnalysis(Long memberId, Long personaId, MultipartFile file,
                                        String speakerName, boolean consentAgreed);
}
