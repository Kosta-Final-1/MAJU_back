package web.mvc.maju_back.common.logging.filter;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** 접근 로그 전용 브라우저 식별자. 인증이나 권한 판단에 사용하지 않는다. */
final class VisitorCookie {
    private static final String NAME = "maju_visitor";
    private static final Pattern UUID_V4 = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}");

    private VisitorCookie() {}

    static String resolve(HttpServletRequest request, HttpServletResponse response) {
        if ("OPTIONS".equals(request.getMethod())
                || request.getRequestURI().equals(request.getContextPath() + "/api/health")) {
            return "-";
        }
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (NAME.equals(cookie.getName()) && cookie.getValue() != null
                        && UUID_V4.matcher(cookie.getValue()).matches()) {
                    return cookie.getValue();
                }
            }
        }
        String id = UUID.randomUUID().toString();
        Cookie cookie = new Cookie(NAME, id);
        cookie.setPath(request.getContextPath() + "/api");
        cookie.setHttpOnly(true);
        cookie.setSecure(true);
        cookie.setAttribute("SameSite", "Lax");
        cookie.setMaxAge((int) TimeUnit.DAYS.toSeconds(30));
        response.addCookie(cookie);
        return id;
    }
}
