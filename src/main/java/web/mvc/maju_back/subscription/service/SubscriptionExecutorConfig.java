package web.mvc.maju_back.subscription.service;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import lombok.extern.slf4j.Slf4j;

//토스 응답을 오래 기다려도 다른 예약 작업이 밀리지 않게 구독 처리는 전용 스레드에서 한다
@Slf4j
@Configuration
@EnableAsync
public class SubscriptionExecutorConfig {

    @Bean
    public ThreadPoolTaskExecutor subscriptionExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("subscription-");
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(0); //앞의 실행이 안 끝났으면 겹쳐 돌리지 않음
        executor.setRejectedExecutionHandler((task, pool) -> log.warn("이전 구독 처리가 끝나지 않아 이번 실행을 건너뜁니다."));
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(70); //진행 중인 결제 결과를 저장하고 종료
        return executor;
    }
}
