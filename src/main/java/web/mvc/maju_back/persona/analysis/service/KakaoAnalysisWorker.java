package web.mvc.maju_back.persona.analysis.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import web.mvc.maju_back.persona.analysis.ai.KakaoAnalysisClient;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;

import java.util.List;

@Slf4j
@Component //service가 spring의 주입을 받아 쓰기 위해서 컴포넌트로 등록함
@RequiredArgsConstructor
public class KakaoAnalysisWorker {

    private final KakaoAnalysisClient aiClient;
    private final KakaoAnalysisJobStateService stateService;

    public void run(Long jobId, String speakerName, List<KakaoMessage> messages){
        log.info("카카오톡 분석 시작");
        try{
            stateService.markProcessing(jobId);
            KakaoAnalysisResult result = aiClient.analyze(speakerName, messages);
            if (result == null) { //AI 응답이 비면 아래 catch에서 FAILED 처리
                throw new IllegalStateException("AI 분석 결과가 비어 있습니다.");
            }
            stateService.markCompleted(jobId, result);
        }catch (Exception e){
            log.error("카카오톡 분석 실패 jobId={}", jobId, e);
            stateService.markFailed(jobId);
            return;
        }
        log.info("카카오톡 분석 완료 jobId={}", jobId);
    }
}
