package web.mvc.maju_back.persona.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@RequiredArgsConstructor
public class PersonaDraftCleanupScheduler {

    private final PersonaService personaService;

    /** 지정된 간격으로 만료 초안을 정리합니다. 서비스 호출마다 별도 트랜잭션을 사용해 정리 대상 전체를 한꺼번에 잠그지 않습니다. */
    @Scheduled(
            fixedDelayString = "${app.persona.draft.cleanup-delay:1h}",
            initialDelayString = "${app.persona.draft.cleanup-delay:1h}"
    )
    public void deleteExpiredDrafts() {
        while (personaService.deleteExpiredDrafts() == PersonaServiceImpl.DRAFT_CLEANUP_BATCH_SIZE) {
            // 각 배치를 별도 트랜잭션으로 끝내 잠금을 오래 유지하지 않습니다.
        }
    }
}
