package web.mvc.maju_back.persona.analysis.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

//ai 분석을 처리할 객체들을 준비하는 설정
@Configuration
public class AnalysisExecutorConfig {

    @Bean
    //시간이 오래걸리는 ai 분석을 요청 스레드와 분석 스레드로 분리해서 실행하도록 함
    public ThreadPoolTaskExecutor analysisExecutor(){
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(20);

        return executor;
    }
}
