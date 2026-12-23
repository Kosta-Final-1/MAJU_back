package web.mvc.maju_back.notification.service;

import java.time.Instant;

/**
 * 기억을 남긴 날이 오늘쯤인 날짜 없는 기억 한 줄이다. 기억 하나가 페르소나마다 한 줄씩 있을 수 있다.
 * personaId가 비어 있으면 나에 대한 기억(페르소나 없음)이라 그 회원의 ACTIVE 페르소나 모두가 챙긴다.
 * createdAt은 기억을 남긴 시각이다. 한국 날짜로 바꿔 오늘과 월·일이 같은지 다시 확인한다.
 */
public record UndatedTarget(
        Long approxMemoryId,
        Long memoryInfoId,
        Long memberId,
        Long personaId,
        Instant createdAt
) implements MemoryRow {
}
