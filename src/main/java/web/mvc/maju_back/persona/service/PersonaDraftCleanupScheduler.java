package web.mvc.maju_back.persona.service;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@RequiredArgsConstructor
@lombok.extern.slf4j.Slf4j
public class PersonaDraftCleanupScheduler {

    private final PersonaService personaService;

    /** 지정된 간격으로 만료 초안을 정리합니다. 서비스 호출마다 별도 트랜잭션을 사용해 정리 대상 전체를 한꺼번에 잠그지 않습니다. */
    @Scheduled(
            fixedDelayString = "${app.persona.draft.cleanup-delay:1h}",
            initialDelayString = "${app.persona.draft.cleanup-delay:1h}"
    )
    public void deleteExpiredDrafts() {
        int deleted;
        long total = 0;
        do {
            deleted = personaService.deleteExpiredDrafts();
            total += deleted;
        } while (deleted == PersonaServiceImpl.DRAFT_CLEANUP_BATCH_SIZE);
        log.info("만료된 초안 정리 deleted={}", total);
    }
}
