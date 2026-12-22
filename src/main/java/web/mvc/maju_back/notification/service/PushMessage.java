package web.mvc.maju_back.notification.service;

/**
 * 기기로 보낼 알림 한 건의 내용이다.
 * link는 알림을 눌렀을 때 열 화면 주소다. FCM이 HTTPS 주소만 받아서 https://로 시작하는 전체 주소를 넣고, 없으면 null로 둔다.
 */
public record PushMessage(String title, String body, String link) {
}
