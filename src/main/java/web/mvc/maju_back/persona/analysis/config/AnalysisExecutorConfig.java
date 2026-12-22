package web.mvc.maju_back.persona.analysis.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import web.mvc.maju_back.common.logging.support.MdcTaskDecorator;

//ai 분석을 처리할 객체들을 준비하는 설정
@Configuration
public class AnalysisExecutorConfig {

    @Bean
    //시간이 오래걸리는 ai 분석을 요청 스레드와 분석 스레드로 분리해서 실행하도록 함
    public ThreadPoolTaskExecutor analysisExecutor(){
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setTaskDecorator(new MdcTaskDecorator());

        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(20);

        //종료할때 실행 중이거나 대기중인 작업은 끊지 않음
        executor.setWaitForTasksToCompleteOnShutdown(true);
        //최대 50초 기다림(Docker의 강제종료 60초보다 짧게)
        executor.setAwaitTerminationSeconds(50);

        return executor;
    }
}
