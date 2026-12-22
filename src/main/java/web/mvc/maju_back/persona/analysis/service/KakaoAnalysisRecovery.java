package web.mvc.maju_back.persona.analysis.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

//서버가 켜질때 이전 서버가 끝내지 못한 작업을 정리한다
//서버가 1대라는 전제(TODO: 여러대로 확장할 경우 바꿔야 함!)
@Slf4j
@Component
@RequiredArgsConstructor
public class KakaoAnalysisRecovery {

    private final Instant startedAt = Instant.now();
    private final KakaoAnalysisJobStateService kakaoAnalysisJobStateService;

    @EventListener(ApplicationReadyEvent.class)
    public void failUnfinishedJobs(){
        //전달된 시각보다 먼저 만든 작업만 찾아서 counting
        int count = kakaoAnalysisJobStateService.markUnfinishedAsFailed(startedAt); //startedAt이 before로 전달됨

        if (count > 0){
            log.warn("끝나지 않은 카카오톡 분석 작업 {} 건을 FAILED로 변경했습니다.", count);
        } else {
            log.info("카카오톡 분석 복구 대상 없음 count=0");
        }
    }

}
