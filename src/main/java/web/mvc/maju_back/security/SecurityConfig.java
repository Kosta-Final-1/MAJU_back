package web.mvc.maju_back.security;

import java.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import web.mvc.maju_back.common.logging.filter.MemberLoggingFilter;

@Configuration
public class SecurityConfig {

    /** 가입, 이메일 중복 확인, 로그인, 상태 확인·지표는 공개하고 나머지 요청에는 Bearer JWT 인증을 적용합니다. */
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, ApiAuthenticationEntryPoint authenticationEntryPoint
    ) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .addFilterAfter(new MemberLoggingFilter(), BearerTokenAuthenticationFilter.class)
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/password-resets", "/api/auth/password-resets/confirm",
                                "/api/auth/signup", "/api/auth/login", "/api/auth/email-availability",
                                "/api/auth/email-verifications", "/api/auth/email-verifications/confirm")
                        .permitAll()
                        // 운영에서는 밖으로 열지 않은 관리 포트(8081)에서만 열리는 상태 확인·지표 주소입니다(MAJU-182)
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/prometheus")
                        .permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions.authenticationEntryPoint(authenticationEntryPoint))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .jwt(Customizer.withDefaults()))
                .build();
    }

    /** 회원 조회와 비밀번호 해시 비교를 담당하는 인증 관리자를 구성합니다. */
    @Bean
    public AuthenticationManager authenticationManager(
            MemberUserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder
    ) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(provider);
    }

    /** 회원가입 시 비밀번호를 해싱하고 로그인 시 비교하는 BCrypt 인코더를 제공합니다. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /** 설정에서 읽은 Base64 값을 검증하고 HS256 서명 키로 변환합니다. */
    @Bean
    public SecretKey jwtSigningKey(@Value("${app.security.jwt.secret-base64}") String encodedSecret) {
        byte[] key;
        try {
            key = Base64.getDecoder().decode(encodedSecret);
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("JWT_SECRET_BASE64 must be valid Base64");
        }
        if (key.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET_BASE64 must decode to at least 32 bytes");
        }
        return new SecretKeySpec(key, "HmacSHA256");
    }

    /** 공유 키로 Access Token에 서명하는 JWT 인코더를 구성합니다. */
    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSigningKey));
    }

    /** JWT의 서명, 발급자, 유효 시간과 로그인 세션 상태를 검증하도록 구성합니다. */
    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtSigningKey, LoginSessionTokenValidator tokenValidator) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(tokenValidator);
        return decoder;
    }
}
