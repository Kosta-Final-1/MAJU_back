package web.mvc.maju_back.common.mail;

import org.springframework.web.util.HtmlUtils;

public interface MailService {
    void sendHtml(String recipient, String subject, String html);

    /** 인증번호나 결제 금액처럼 한 가지 값을 강조하는 안내 메일. 입력은 모두 일반 텍스트다. */
    default void sendNotice(String recipient, String title, String description, String highlight, String footer) {
        if (title.contains("\r") || title.contains("\n")) {
            throw new IllegalArgumentException("메일 제목에는 줄바꿈을 사용할 수 없습니다.");
        }
        sendHtml(recipient, "[MAJU] " + title, """
                <div lang="ko" style="font-family:sans-serif;color:#232333">
                  <h2>MAJU %s</h2>
                  <p>%s</p>
                  <strong style="font-size:28px">%s</strong>
                  <p>%s</p>
                </div>
                """.formatted(HtmlUtils.htmlEscape(title), HtmlUtils.htmlEscape(description),
                HtmlUtils.htmlEscape(highlight), HtmlUtils.htmlEscape(footer)));
    }
}
