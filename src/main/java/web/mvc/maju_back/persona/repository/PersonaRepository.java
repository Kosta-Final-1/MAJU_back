package web.mvc.maju_back.persona.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.querydsl.core.types.Predicate;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.querydsl.ListQuerydslPredicateExecutor;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;

public interface PersonaRepository extends JpaRepository<Persona, Long>, ListQuerydslPredicateExecutor<Persona> {

    /** 목록 카드에 이름이 필요하므로 상세정보를 함께 조회해 페르소나마다 추가 조회가 생기지 않게 한다 */
    @Override
    @EntityGraph(attributePaths = "personaInfo")
    List<Persona> findAll(Predicate predicate, Sort sort);

    /** 이어서 쓸 수 있는 미만료 초안을 최근 수정순으로 조회합니다. 목록의 이름을 가져올 때 상세정보별 추가 조회를 줄입니다. */
    @EntityGraph(attributePaths = "personaInfo")
    List<Persona> findByMemberIdAndStatusAndDeletedAtIsNullAndUpdatedAtAfterOrderByUpdatedAtDescIdDesc(
            Long memberId, PersonaStatus status, Instant cutoff);

    /** 상세 조회 시 ID와 소유자를 함께 확인해 본인의 삭제되지 않은 페르소나만 가져옵니다. */
    Optional<Persona> findByIdAndMemberIdAndDeletedAtIsNull(Long id, Long memberId);

    /** 수정과 활성화 시 소유한 페르소나 행을 잠가 같은 초안의 정리 작업과 겹치지 않도록 합니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Persona p where p.id = :id and p.member.id = :memberId and p.deletedAt is null")
    Optional<Persona> findOwnedForUpdate(@Param("id") Long id, @Param("memberId") Long memberId);

    /** 정리할 만료 초안을 오래된 순서로 제한해 조회하고, 삭제를 마칠 때까지 해당 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Persona> findByStatusAndDeletedAtIsNullAndUpdatedAtLessThanEqualOrderByUpdatedAtAscIdAsc(
            PersonaStatus status, Instant cutoff, Pageable pageable);
}
