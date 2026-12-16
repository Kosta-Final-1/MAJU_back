package web.mvc.maju_back.chat.client;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** embedding-server를 부를 RestClient를 만듭니다. */
@Configuration
public class EmbeddingClientConfig {

    /**
     * Spring Boot가 준비한 빌더에 주소와 연결·응답 시간 제한을 넣어 RestClient를 만듭니다.
     * Boot 빌더를 써야 모니터링(Micrometer) 측정 설정이 자동으로 붙습니다.
     */
    @Bean
    public RestClient embeddingRestClient(
            RestClient.Builder restClientBuilder,
            @Value("${app.embedding.base-url:http://localhost:8000}") String baseUrl,
            @Value("${app.embedding.connect-timeout-ms:2000}") long connectTimeoutMs,
            @Value("${app.embedding.read-timeout-ms:35000}") long readTimeoutMs) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        return restClientBuilder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
