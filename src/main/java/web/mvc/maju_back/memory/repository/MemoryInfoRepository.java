package web.mvc.maju_back.memory.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import web.mvc.maju_back.memory.domain.MemoryInfo;

import java.util.List;

public interface MemoryInfoRepository extends JpaRepository<MemoryInfo, Long> {

    //나에 대한 기억 목록: 내 기억 중 날짜 행의 subject가 USER인 기억, 최신순
    @Query("""
            select distinct m from MemoryInfo m
            left join m.exactMemories e
            left join m.approxMemories a
            where m.member.id = :memberId
              and m.deletedAt is null
              and (e.memorySubject = 'USER' or a.memorySubject = 'USER')
            order by m.id desc
            """)
    List<MemoryInfo> findUserMemories(@Param("memberId") Long memberId);

    //페르소나에 대한 기억 목록: 그 페르소나에 연결된 PERSONA 기억, 최신순
    @Query("""
            select distinct m from MemoryInfo m
            left join m.exactMemories e
            left join m.approxMemories a
            where m.deletedAt is null
              and ((e.persona.id = :personaId and e.memorySubject = 'PERSONA')
                or (a.persona.id = :personaId and a.memorySubject = 'PERSONA'))
            order by m.id desc
            """)
    List<MemoryInfo> findPersonaMemories(@Param("personaId") Long personaId);

    //스케쥴러를 통해서 draft 상태인 persona를 삭제할때, 기억도 함께 삭제하기 위해 조회하는 용도(기억 삭제 -> 페르소나 삭제)
    @Query("""
            select distinct m from MemoryInfo m
            left join m.exactMemories e
            left join m.approxMemories a
            where (e.persona.id in :personaIds and e.memorySubject = 'PERSONA')
               or (a.persona.id in :personaIds and a.memorySubject = 'PERSONA')
            """)
    List<MemoryInfo> findAllPersonaMemories(@Param("personaIds") List<Long> personaIds);
}
