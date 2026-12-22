package web.mvc.maju_back.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;
import web.mvc.maju_back.auth.exception.SessionStoreUnavailableException;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.common.logging.advice.ResponseLoggingAdvice;

@Component
@RequiredArgsConstructor
public class ApiAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final JsonMapper jsonMapper;
    private final BearerTokenAuthenticationEntryPoint bearerEntryPoint = new BearerTokenAuthenticationEntryPoint();

    /** Bearer 응답 헤더를 구성한 뒤 인증 오류 JSON을 작성합니다. */
    @Override
    public void commence(
            HttpServletRequest request, HttpServletResponse response, AuthenticationException exception
    ) throws IOException {
        if (exception.getCause() instanceof SessionStoreUnavailableException) {
            response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            jsonMapper.writeValue(response.getOutputStream(),
                    ResponseLoggingAdvice.capture(request, ApiError.sessionStoreUnavailable()));
            return;
        }
        bearerEntryPoint.commence(request, response, exception);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        jsonMapper.writeValue(
                response.getOutputStream(),
                ResponseLoggingAdvice.capture(request, ApiError.unauthorized())
        );
    }
}
