package web.mvc.maju_back.notification.service;

/**
 * 오늘 챙길 기억 한 줄의 공통 모양이다. 날짜 있는 기억(AnniversaryTarget)과 날짜 없는 기억(UndatedTarget)이 함께 쓴다.
 * 두 종류 모두 "누가 보낼지"와 "재시도해도 되는지"를 같은 규칙으로 정해서, 그 코드를 한 번만 쓰려고 둔다.
 * personaId가 비어 있으면 나에 대한 기억이라 그 회원의 ACTIVE 페르소나 모두가 챙긴다.
 */
public interface MemoryRow {

    Long memberId();

    Long memoryInfoId();

    Long personaId();
}
