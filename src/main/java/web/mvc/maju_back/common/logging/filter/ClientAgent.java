package web.mvc.maju_back.common.logging.filter;

import java.util.Locale;

/** 원본 User-Agent 대신 알려진 분류 값만 기록한다. */
record ClientAgent(String device, String os, String browser) {
    static ClientAgent parse(String header) {
        String ua = header == null ? "" : header.toLowerCase(Locale.ROOT);
        String os = os(ua);
        return new ClientAgent(device(ua, os), os, browser(ua));
    }

    private static String device(String ua, String os) {
        if (ua.contains("bot") || ua.contains("spider") || ua.contains("crawler")) return "Bot";
        if (ua.contains("ipad") || ua.contains("tablet") || ua.contains("kindle")
                || (ua.contains("macintosh") && ua.contains("mobile"))
                || (os.equals("Android") && !ua.contains("mobile"))) return "Tablet";
        if (ua.contains("mobile") || os.equals("iOS")) return "Mobile";
        return os.equals("Unknown") ? "Unknown" : "Desktop";
    }

    private static String os(String ua) {
        if (ua.contains("iphone") || ua.contains("ipad") || ua.contains("ipod")
                || (ua.contains("macintosh") && ua.contains("mobile"))) return "iOS";
        if (ua.contains("android")) return "Android";
        if (ua.contains("windows")) return "Windows";
        if (ua.contains("cros ")) return "ChromeOS";
        if (ua.contains("macintosh") || ua.contains("mac os x")) return "macOS";
        if (ua.contains("linux")) return "Linux";
        return "Unknown";
    }

    private static String browser(String ua) {
        // Chromium 기반 브라우저는 Chrome과 Safari 토큰도 함께 전송한다.
        if (ua.contains("kakaotalk")) return "KakaoTalk";
        if (ua.contains("whale/")) return "Whale";
        if (ua.contains("naver(")) return "Naver";
        if (ua.contains("samsungbrowser/")) return "SamsungInternet";
        if (ua.contains("edg/") || ua.contains("edga/") || ua.contains("edgios/")
                || ua.contains("edge/")) return "Edge";
        if (ua.contains("opr/") || ua.contains("opera")) return "Opera";
        if (ua.contains("firefox/") || ua.contains("fxios/")) return "Firefox";
        if (ua.contains("; wv)")) return "WebView";
        if (ua.contains("chrome/") || ua.contains("crios/")) return "Chrome";
        if (ua.contains("safari/") && ua.contains("version/")) return "Safari";
        return "Unknown";
    }
}
