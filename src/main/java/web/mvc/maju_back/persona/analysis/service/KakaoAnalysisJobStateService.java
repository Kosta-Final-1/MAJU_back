package web.mvc.maju_back.persona.analysis.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.repository.KakaoAnalysisJobRepository;

@Service
@RequiredArgsConstructor
public class KakaoAnalysisJobStateService {

    private final KakaoAnalysisJobRepository kakaoAnalysisJobRepository;

    @Transactional
    public void markProcessing(Long jobId){
        find(jobId).start(); //job id에 해당하는 작업을 가져와서 start
    }

    @Transactional
    public void markCompleted(Long jobId, KakaoAnalysisResult result){
        find(jobId).complete(result);
    }

    @Transactional
    public void markFailed(Long jobId, String errorCode){
        find(jobId).fail(errorCode);
    }

    private KakaoAnalysisJob find(Long jobId){
        return kakaoAnalysisJobRepository.findById(jobId).orElseThrow();
    }
}
