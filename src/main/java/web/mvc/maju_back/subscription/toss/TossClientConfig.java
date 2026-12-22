package web.mvc.maju_back.subscription.toss;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Duration;

//토스페이먼츠를 부를 RestClient를 만듦
@Configuration
public class TossClientConfig {

    //토스는 자동결제 API의 응답 제한을 60초 이상으로 권장하기 때문에 60초로 설정
    @Bean
    public RestClient tossRestClient(
            RestClient.Builder restClientBuilder,
            @Value("${app.toss.base-url:https://api.tosspayments.com}") String baseUrl,
            @Value("${app.toss.connect-timeout-ms:3000}") long connectTimeoutMs,
            @Value("${app.toss.read-timeout-ms:65000}") long readTimeoutMs) {
        //SimpleClientHttpRequestFactory: 실제로 외부와 통신하기 위한 커넥션을 열고 소켓으로 보내는 일을 함
        //소켓: 두 컴퓨터가 네트워크로 데이터를 주고받기 위해 운영체제가 만들어주는 통로
        //커넥션: 통로를 통해 두 컴퓨터가 맺은 연결 상태
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofMillis(connectTimeoutMs));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        return restClientBuilder
                .baseUrl(baseUrl) //토스 서버에 앞부분 주소 설정해서 가져다 사용("https://api.tosspayments.com .. ")
                .requestFactory(requestFactory)
                .build();
    }
}
