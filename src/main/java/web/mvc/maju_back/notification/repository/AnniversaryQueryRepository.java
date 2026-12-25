package web.mvc.maju_back.notification.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.memory.domain.ExactMemory;
import web.mvc.maju_back.notification.service.AnniversaryTarget;
import web.mvc.maju_back.notification.service.UndatedTarget;

/**
 * 기념일 알림 대상을 찾는다. 기억·페르소나 테이블은 팀원 코드라 그 Repository를 고치지 않고 여기서 조회만 한다.
 * 저장·삭제가 필요 없어서 JpaRepository가 아니라 Repository를 상속한다.
 */
public interface AnniversaryQueryRepository extends Repository<ExactMemory, Long> {

    /**
     * 오늘과 월·일이 같은 기억을 찾는다. 연도는 보지 않아 매년 반복된다.
     * 삭제한 기억, 탈퇴한 회원, 쓰지 않는 페르소나의 기억은 뺀다. 나에 대한 기억(페르소나 없음)은 그대로 둔다.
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
     * 여러 회원의 ACTIVE 페르소나를 [회원 id, 페르소나 id, 이름, 관계, 말투]로 한 번에 가져온다. 회원마다 따로 조회하지 않게 한다.
     * 이름은 알림 제목에 쓴다. 나에 대한 기억(페르소나 없음)이면 오후·저녁에 보낼 페르소나를 돌아가며 고르려고 id 순서로 고정한다.
     */
    @Query("""
            select p.member.id, p.id, personaInfo.name, personaInfo.relationshipDescription, personaInfo.speechStyle
            from Persona p join p.personaInfo personaInfo
            where p.member.id in :memberIds
              and p.status = web.mvc.maju_back.persona.domain.PersonaStatus.ACTIVE
              and p.deletedAt is null
            order by p.member.id, p.id
            """)
    List<Object[]> findActivePersonas(@Param("memberIds") Collection<Long> memberIds);

    /**
     * 공휴일 알림을 받을 수 있는 회원의 ACTIVE 페르소나를 [회원 id, 페르소나 id, 이름, 관계, 말투]로 가져온다.
     * 공휴일은 기억과 상관없이 모든 회원이 대상이다.
     * 푸시 기기가 없는 회원은 보내지도 못할 계획만 쌓이므로 뺀다.
     * findActivePersonas와 같은 순서(회원, id)라 묶는 코드를 같이 쓴다.
     */
    @Query("""
            select m.id, p.id, personaInfo.name, personaInfo.relationshipDescription, personaInfo.speechStyle
            from Persona p
                join p.member m
                join p.personaInfo personaInfo
            where m.status = web.mvc.maju_back.member.domain.MemberStatus.ACTIVE
              and p.status = web.mvc.maju_back.persona.domain.PersonaStatus.ACTIVE
              and p.deletedAt is null
              and exists (
                  select 1 from PushDevice device where device.memberId = m.id)
            order by m.id, p.id
            """)
    List<Object[]> findPushablePersonas();

    /**
     * 날짜 없는 기억 중 기억을 남긴 날(created_at)의 월·일이 후보 안에 있는 줄을 찾는다.
     * 후보는 어제·오늘·내일이라 넉넉하다. 시간대 때문에 DB 월·일이 한국 날짜와 하루 다를 수 있어서다.
     * 정확한 한국 날짜 비교는 서비스에서 UndatedDays.isToday로 한 번 더 한다.
     * createdBefore(올해 1월 1일 0시, 한국)보다 먼저 남긴 기억만 찾는다.
     * 나머지 조건(삭제·탈퇴·비활성 페르소나·보내지 않을 카테고리)은 findTargets와 같다.
     */
    @Query("""
            select new web.mvc.maju_back.notification.service.UndatedTarget(
                a.id, info.id, m.id, p.id, info.createdAt)
            from ApproxMemory a
                join a.memoryInfo info
                join info.member m
                left join a.persona p
            where extract(month from info.createdAt) in :months
              and extract(day from info.createdAt) in :days
              and info.createdAt < :createdBefore
              and info.deletedAt is null
              and m.status = web.mvc.maju_back.member.domain.MemberStatus.ACTIVE
              and (p is null
                   or (p.status = web.mvc.maju_back.persona.domain.PersonaStatus.ACTIVE and p.deletedAt is null))
              and not exists (
                  select 1 from MemoryInfo excluded join excluded.memoryCategories category
                  where excluded = info and category in :excludedCategories)
            order by m.id, info.id, a.id
            """)
    List<UndatedTarget> findUndatedTargets(
            @Param("months") Collection<Integer> months,
            @Param("days") Collection<Integer> days,
            @Param("createdBefore") Instant createdBefore,
            @Param("excludedCategories") Collection<String> excludedCategories);

    /**
     * 알림 문구를 AI로 다시 쓸 때 필요한 페르소나 정보를 한 번에 가져온다.
     * [페르소나 id, 이름, 호칭, 관계, 성격, 말투, 카톡 분석 결과] 순서다.
     * 카톡 분석 없이 만든 페르소나도 빠지지 않게 분석은 left join 한다. 분석이 없으면 마지막 칸이 null이다.
     * 그새 삭제된 페르소나는 가져오지 않는다. 그때는 고정 문구로 보낸다.
     */
    @Query("""
            select p.id, info.name, info.userCallName, info.relationshipDescription,
                   info.personalityDescription, info.speechStyle, job.resultJson
            from Persona p
                join p.personaInfo info
                left join info.kakaoAnalysisJob job
            where p.id in :personaIds
              and p.deletedAt is null
            """)
    List<Object[]> findPersonaTones(@Param("personaIds") Collection<Long> personaIds);
}
