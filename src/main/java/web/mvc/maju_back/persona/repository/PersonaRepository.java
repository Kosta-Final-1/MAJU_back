package web.mvc.maju_back.persona.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;

public interface PersonaRepository extends JpaRepository<Persona, Long> {

    long countByMemberIdAndStatusNotAndDeletedAtIsNull(Long memberId, PersonaStatus status);

    //회원이 사용하고 있는 페르소나가 몇개인지 세는 메서드(ex. active인 페르소나, DRAFT인 페르소나 등)
    long countByMemberIdAndStatusAndDeletedAtIsNull(Long memberId, PersonaStatus status);

    /** 목록에 이름을 보여 줘야 해서 상세정보도 한 번에 같이 가져온다. 페르소나마다 쿼리가 한 번씩 더 나가는 것을 막는다. */
    @EntityGraph(attributePaths = "personaInfo")
    List<Persona> findByMemberIdAndStatusNotAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
            Long memberId, PersonaStatus excludedStatus);

    //최근 수정한 것부터. 남길 것과 되살릴 것을 고를 때 사용
    List<Persona> findByMemberIdAndStatusAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
            Long memberId, PersonaStatus status);

    /**
     * 구독 만료나 선택으로 켜고 끄는 것은 내용을 고친 것이 아니다.
     * 엔티티를 바꾸면 수정 시각이 갱신돼 목록 맨 앞으로 오므로 상태만 직접 바꾼다. 읽어 둔 엔티티에는 반영되지 않는다.
     */
    @Modifying(flushAutomatically = true)
    @Query("update Persona p set p.status = :status where p.id in :ids")
    void changeStatus(@Param("ids") List<Long> ids, @Param("status") PersonaStatus status);

    /** 상세 조회에서 만드는 중인 초안을 빼고 본인의 완성된 페르소나 한 개만 가져온다. */
    Optional<Persona> findByIdAndMemberIdAndStatusNotAndDeletedAtIsNull(
            Long id, Long memberId, PersonaStatus excludedStatus);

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
