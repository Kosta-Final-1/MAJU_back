package web.mvc.maju_back.common.logging.support;

import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;

/** HTTP 응답, SQL, 대화 내용이 섞일 수 있는 예외 메시지 대신 유형과 호출 위치만 출력한다. */
public class SafeExceptionConverter extends ClassicConverter {
    @Override
    public String convert(ILoggingEvent event) {
        StringBuilder out = new StringBuilder();
        IThrowableProxy cause = event.getThrowableProxy();
        for (int depth = 0; cause != null && depth < 5; depth++, cause = cause.getCause()) {
            out.append("    exception=").append(cause.getClassName()).append(System.lineSeparator());
            int count = 0;
            var frames = cause.getStackTraceElementProxyArray();
            if (frames == null) {
                continue;
            }
            for (var entry : frames) {
                var frame = entry.getStackTraceElement();
                if (count == 0 || frame.getClassName().startsWith("web.mvc.maju_back.")) {
                    out.append("        at ").append(frame).append(System.lineSeparator());
                    if (++count == 8) {
                        break;
                    }
                }
            }
        }
        return out.toString();
    }
}
