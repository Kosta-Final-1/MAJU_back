package web.mvc.maju_back.common.logging.support;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.spi.LoggingEventBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.web.util.pattern.PathPattern;

@Component
public class RequestLogExtractor {
    private static final List<String> IDS = List.of("roomId", "messageId", "personaId", "memoryId", "imageId", "jobId");
    private static final Pattern NUMERIC_ID = Pattern.compile("[0-9]{1,19}");

    private final ObjectFactory<RequestMappingHandlerMapping> mappings;

    public RequestLogExtractor(@Qualifier("requestMappingHandlerMapping")
                               ObjectFactory<RequestMappingHandlerMapping> mappings) {
        this.mappings = mappings;
    }

    static boolean validId(String value) {
        return value != null && NUMERIC_ID.matcher(value).matches();
    }

    /** 원본 URI, 쿼리, 본문 대신 MVC가 매핑한 경로와 허용된 식별자만 사용한다. */
    public String path(HttpServletRequest request, LoggingEventBuilder event, int status) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        if (pattern == null && (status == 401 || status == 403 || status == 503)) {
            return registeredPath(request);
        }
        if (!(pattern instanceof String path) || !path.startsWith("/api/") || path.contains("*")) {
            return "UNMATCHED";
        }
        if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variables) {
            for (String key : IDS) {
                if (variables.get(key) instanceof String value && validId(value)) {
                    event.addKeyValue(key, value);
                    path = path.replace("{" + key + "}", value);
                }
            }
        }
        return path;
    }

    /** 인증 단계에서는 MVC 매핑 전이므로 등록된 경로 패턴만 반환하고 입력값은 출력하지 않는다. */
    private String registeredPath(HttpServletRequest request) {
        var path = PathContainer.parsePath(request.getRequestURI().substring(request.getContextPath().length()));
        // /messages/search가 /messages/{messageId}보다 우선하도록 MVC와 같은 기준을 적용한다.
        PathPattern best = null;
        for (var mapping : mappings.getObject().getHandlerMethods().keySet()) {
            var methods = mapping.getMethodsCondition().getMethods();
            var patterns = mapping.getPathPatternsCondition();
            if (patterns == null || methods.stream().noneMatch(method -> method.name().equals(request.getMethod()))) {
                continue;
            }
            for (var pattern : patterns.getPatterns()) {
                if (pattern.getPatternString().startsWith("/api/") && pattern.matches(path)
                        && (best == null || PathPattern.SPECIFICITY_COMPARATOR.compare(pattern, best) < 0)) {
                    best = pattern;
                }
            }
        }
        return best == null ? "UNMATCHED" : best.getPatternString();
    }
}
