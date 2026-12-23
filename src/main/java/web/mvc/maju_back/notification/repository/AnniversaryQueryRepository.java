package web.mvc.maju_back.notification.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.memory.domain.ExactMemory;
import web.mvc.maju_back.notification.service.AnniversaryTarget;

/**
 * 기념일 알림 대상을 찾는다. 기억·페르소나 테이블은 팀원 코드라 그 Repository를 고치지 않고 여기서 조회만 한다.
 * 저장·삭제가 필요 없어서 JpaRepository가 아니라 Repository를 상속한다.
 */
public interface AnniversaryQueryRepository extends Repository<ExactMemory, Long> {

    /**
     * 오늘과 월·일이 같은 기억을 찾는다. 연도는 보지 않아 매년 반복된다.
     * 삭제한 기억, 탈퇴한 회원, 쓰지 않는 페르소나의 기억은 뺀다. "나의 날"(페르소나 없음)은 그대로 둔다.
     * 보내지 않을 카테고리가 하나라도 붙은 기억은 뺀다. 카테고리가 없거나 직접 입력한 카테고리만 있으면 보낸다.
     */
    @Query("""
            select new web.mvc.maju_back.notification.service.AnniversaryTarget(
                e.id, info.id, m.id, p.id, info.title, e.memoryDate)
            from ExactMemory e
                join e.memoryInfo info
                join info.member m
                left join e.persona p
            where extract(month from e.memoryDate) = :month
              and extract(day from e.memoryDate) in :days
              and info.deletedAt is null
              and m.status = web.mvc.maju_back.member.domain.MemberStatus.ACTIVE
              and (p is null
                   or (p.status = web.mvc.maju_back.persona.domain.PersonaStatus.ACTIVE and p.deletedAt is null))
              and not exists (
                  select 1 from MemoryInfo excluded join excluded.memoryCategories category
                  where excluded = info and category in :excludedCategories)
            order by m.id, info.id, e.id
            """)
    List<AnniversaryTarget> findTargets(
            @Param("month") int month,
            @Param("days") Collection<Integer> days,
            @Param("excludedCategories") Collection<String> excludedCategories);

    /** 문구를 고르려고 기억마다 붙은 카테고리를 한 번에 가져온다. 기억마다 따로 조회하지 않게 한다. [기억 id, 카테고리] 쌍이다. */
    @Query("""
            select info.id, category
            from MemoryInfo info join info.memoryCategories category
            where info.id in :memoryInfoIds
            """)
    List<Object[]> findCategories(@Param("memoryInfoIds") Collection<Long> memoryInfoIds);

    /**
     * 여러 회원의 ACTIVE 페르소나를 [회원 id, 페르소나 id, 이름]으로 한 번에 가져온다. 회원마다 따로 조회하지 않게 한다.
     * 이름은 알림 제목에 쓴다. "나의 날"에 오후·저녁에 보낼 페르소나를 돌아가며 고르려고 id 순서로 고정한다.
     */
    @Query("""
            select p.member.id, p.id, personaInfo.name
            from Persona p join p.personaInfo personaInfo
            where p.member.id in :memberIds
              and p.status = web.mvc.maju_back.persona.domain.PersonaStatus.ACTIVE
              and p.deletedAt is null
            order by p.member.id, p.id
            """)
    List<Object[]> findActivePersonas(@Param("memberIds") Collection<Long> memberIds);
}
