package web.mvc.maju_back.common.logging.filter;

import io.netty.util.NetUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import java.io.IOException;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import web.mvc.maju_back.common.logging.support.LoggingContext;
import web.mvc.maju_back.common.logging.advice.ResponseLoggingAdvice;
import web.mvc.maju_back.common.logging.support.RequestLogExtractor;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestLoggingFilter extends OncePerRequestFilter {
    private static final Logger ACCESS = LoggerFactory.getLogger("ACCESS");
    private static final Logger LOG = LoggerFactory.getLogger(RequestLoggingFilter.class);
    private final RequestLogExtractor extractor;

    private final java.util.List<IpAddressMatcher> proxies;

    public RequestLoggingFilter(RequestLogExtractor extractor,
            @Value("${MAJU_LOG_PROXY_CIDRS:}") String cidrs) {
        this.extractor = extractor;
        proxies = java.util.Arrays.stream(cidrs.split(",")).map(String::trim)
                .filter(s -> !s.isEmpty()).map(IpAddressMatcher::new).toList();
    }

    private boolean trustedProxy(HttpServletRequest request) {
        return proxies.stream().anyMatch(proxy -> proxy.matches(request.getRemoteAddr()));
    }

    private boolean isAlbHealthCheck(HttpServletRequest request) {
        return "GET".equals(request.getMethod())
                && request.getRequestURI().equals(request.getContextPath() + "/api/health")
                && request.getQueryString() == null
                && "ELB-HealthChecker/2.0".equals(request.getHeader("User-Agent"))
                && request.getHeader("X-Forwarded-For") == null
                && trustedProxy(request);
    }

    private String clientIp(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        if (!trustedProxy(request)) {
            return peer;
        }
        // ALB append 모드에서는 마지막 헤더의 마지막 값만 ALB가 추가한 주소다.
        var headers = request.getHeaders("X-Forwarded-For");
        String last = "";
        while (headers.hasMoreElements()) {
            last = headers.nextElement();
        }
        String ip = last.substring(last.lastIndexOf(',') + 1).trim();
        if (ip.startsWith("[") && ip.matches("\\[[0-9a-fA-F:.]+\\]:[0-9]{1,5}")) {
            ip = ip.substring(1, ip.indexOf(']'));
        } else if (ip.matches("[0-9.]+:[0-9]{1,5}")) {
            ip = ip.substring(0, ip.indexOf(':'));
        }
        return ip.length() <= 45 && ip.matches("[0-9a-fA-F:.]+")
                && (NetUtil.isValidIpV4Address(ip) || NetUtil.isValidIpV6Address(ip)) ? ip : peer;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long start = System.nanoTime();
        try (var context = new LoggingContext()) {
            String visitorId = VisitorCookie.resolve(request, response);
            Throwable failure = null;
            try {
                chain.doFilter(request, response);
            } catch (IOException | ServletException | RuntimeException | Error ex) {
                failure = ex;
                throw ex;
            } finally {
                // 미처리 예외가 컨테이너로 전파될 때 응답 상태가 아직 200일 수 있다.
                int status = response.getStatus();
                if (failure != null && !response.isCommitted() && status < 400) {
                    status = 500;
                }
                writeAccessLog(request, status, start, failure, visitorId);
            }
        }
    }

    private void writeAccessLog(HttpServletRequest request, int status, long start, Throwable thrown,
            String visitorId) {
        try {
            if (thrown == null && status == 200 && isAlbHealthCheck(request)) {
                return;
            }
            MDC.put("duration", Long.toString(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start)));
            Level level = status >= 500 ? Level.ERROR : (status == 401 || status == 403 ? Level.WARN : Level.INFO);
            MDC.put("clientIp", clientIp(request));
            ClientAgent agent = ClientAgent.parse(request.getHeader("User-Agent"));
            MDC.put("visitorId", visitorId);
            MDC.put("device", agent.device());
            MDC.put("os", agent.os());
            MDC.put("browser", agent.browser());
            var event = ACCESS.atLevel(level);
            String path = extractor.path(request, event, status);
            if (request.getAttribute(ResponseLoggingAdvice.JOB_ID) instanceof Long jobId) {
                event.addKeyValue("jobId", jobId);
            }
            String method = request.getMethod();
            HttpStatus code = HttpStatus.resolve(status);
            if (status >= 400) {
                Object captured = request.getAttribute(ResponseLoggingAdvice.ERROR_CODE);
                String errorCode = captured instanceof String value ? value :
                        (code == null ? "HTTP_" + status : code.name());
                MDC.put("errorCode", errorCode);
                if (status >= 500) {
                    LOG.error("API 처리 실패 path={} status={} errorCode={}", path, status, errorCode, thrown);
                }
            }
            event.log("{} {} | {} {}", method.matches("[A-Z]{1,16}") ? method : "UNKNOWN",
                    path, status, code == null ? "UNKNOWN" : code.name());
        } catch (RuntimeException ignored) {
            // 실패한 로거로 다시 기록하면 원래 요청 예외를 덮어쓸 수 있다.
        }
    }
}
