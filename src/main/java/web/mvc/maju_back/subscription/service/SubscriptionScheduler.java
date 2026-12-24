package web.mvc.maju_back.subscription.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

//매일 09~20시 매시 정각. 그 시각에 서버가 꺼져 있었어도 다음 실행에서 처리됨
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class SubscriptionScheduler {

    private final SubscriptionRepository subscriptionRepository;
    private final SubscriptionCancelService cancelService;
    private final SubscriptionRenewalService renewalService;

    @Async("subscriptionExecutor")
    @Scheduled(cron = "${app.subscription.cron:0 0 9-20 * * *}", zone = "Asia/Seoul")
    public void run() {
        Instant now = Instant.now();
        subscriptionRepository.findMemberIdsToExpire(now.minus(1, ChronoUnit.DAYS))
                .forEach(memberId -> safely(memberId, () -> cancelService.expireCanceled(memberId, now)));
        subscriptionRepository.findMemberIdsToBill(now)
                .forEach(memberId -> safely(memberId, () -> renewalService.renew(memberId, now)));
    }

    //한 명이 실패해도 나머지는 계속 처리. 예외 메시지에는 빌링키가 섞일 수 있어 종류만 남김
    private void safely(Long memberId, Runnable task) {
        try {
            task.run();
        } catch (RuntimeException e) {
            log.error("구독 처리 실패 memberId={} error={}", memberId, e.getClass().getSimpleName());
        }
    }
}
