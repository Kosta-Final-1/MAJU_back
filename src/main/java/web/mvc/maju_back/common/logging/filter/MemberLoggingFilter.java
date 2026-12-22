package web.mvc.maju_back.common.logging.filter;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import web.mvc.maju_back.common.logging.support.LoggingContext;

/** Security 체인에서만 실행한다. 요청 로그 기록이 끝날 때까지 회원 ID를 유지한다. */
public class MemberLoggingFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt && jwt.isAuthenticated()) {
            LoggingContext.identify(jwt.getToken().getSubject());
        }
        chain.doFilter(request, response);
    }
}
