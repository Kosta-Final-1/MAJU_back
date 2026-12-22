package web.mvc.maju_back.common.logging.advice;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.persona.analysis.dto.AnalysisJobResponse;

@RestControllerAdvice
public class ResponseLoggingAdvice implements ResponseBodyAdvice<Object> {
    public static final String ERROR_CODE = ResponseLoggingAdvice.class.getName() + ".code";
    public static final String JOB_ID = ResponseLoggingAdvice.class.getName() + ".jobId";

    public static ApiError capture(HttpServletRequest request, ApiError error) {
        if (error.code() != null && error.code().matches("[A-Z][A-Z0-9_]{0,99}")) {
            request.setAttribute(ERROR_CODE, error.code());
        }
        return error;
    }

    @Override
    public boolean supports(MethodParameter parameter, Class<? extends HttpMessageConverter<?>> converter) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter parameter, MediaType mediaType,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request, ServerHttpResponse response) {
        if (request instanceof ServletServerHttpRequest servlet) {
            if (body instanceof ApiError error) {
                capture(servlet.getServletRequest(), error);
            } else if (body instanceof AnalysisJobResponse job) {
                servlet.getServletRequest().setAttribute(JOB_ID, job.jobId());
            }
        }
        return body;
    }
}
