package web.mvc.maju_back.auth.session;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.protocol.CommandType;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class SessionRedisConfig {

    @Bean
    LettuceClientOptionsBuilderCustomizer sessionCommandPolicy() {
        // 재연결은 유지하되, 이전 트랜잭션의 쓰기를 새 연결에서 재실행하지 않습니다.
        return builder -> builder.disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS)
                .replayFilter(command -> command.getType() == CommandType.EVAL
                        || command.getType() == CommandType.EVALSHA
                        || command.getType() == CommandType.DEL
                        || command.getType() == CommandType.HDEL);
    }
}
