package web.mvc.maju_back.persona.analysis.service;

import org.springframework.web.multipart.MultipartFile;
import web.mvc.maju_back.persona.analysis.dto.AnalysisJobResponse;
import web.mvc.maju_back.persona.analysis.dto.AnalysisJobResultResponse;

public interface KakaoAnalysisService {

    //카카오톡 txt 파일에 담긴 말투 분석 요청
    AnalysisJobResponse requestAnalysis(Long memberId, MultipartFile file,
                                        String speakerName, boolean consentAgreed);

    //분석 작업의 상태와 결과 조회
    AnalysisJobResultResponse getResult(Long memberId, Long jobId);
}
