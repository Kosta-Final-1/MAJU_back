package web.mvc.maju_back.notification.service;

import java.time.LocalDate;

/**
 * 오늘이 기념일인 기억 한 줄이다. 기억 하나가 페르소나마다 한 줄씩 있을 수 있다.
 * personaId가 비어 있으면 나에 대한 기억(페르소나 없음)이라 그 회원의 ACTIVE 페르소나 모두가 챙긴다.
 */
public record AnniversaryTarget(
        Long exactMemoryId,
        Long memoryInfoId,
        Long memberId,
        Long personaId,
        String title,
        LocalDate memoryDate
) implements MemoryRow {
}
