package web.mvc.maju_back.subscription.mail;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import lombok.extern.slf4j.Slf4j;

//메일 발송이 결제 응답을 늦추지 않도록 별도 스레드에서 실행한다
@Slf4j
@Configuration
@EnableAsync
public class MailExecutorConfig {

    @Bean
    public ThreadPoolTaskExecutor mailExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("mail-");
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(100);
        //대기열이 차도 결제 요청에 예외가 올라가지 않게 로그만 남김
        executor.setRejectedExecutionHandler((task, pool) -> log.warn("메일 대기열이 가득 차 발송을 건너뜁니다."));
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(5);
        return executor;
    }
}
