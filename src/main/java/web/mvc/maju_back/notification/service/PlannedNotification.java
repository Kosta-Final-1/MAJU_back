package web.mvc.maju_back.notification.service;

import java.time.LocalDate;

/**
 * 이번 시간대에 보내기로 정한 알림 한 건이다. 발송 기록(notification_deliveries) 한 행이 된다.
 * memoryInfoId와 personaId는 누르면 갈 채팅방을 찾는 데 쓴다.
 */
public record PlannedNotification(
        Long memberId,
        Long memoryInfoId,
        Long personaId,
        String occasionKey,
        LocalDate occasionDate,
        String title,
        String content
) {
}
