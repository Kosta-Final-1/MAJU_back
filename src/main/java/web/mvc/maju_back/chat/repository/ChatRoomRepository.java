package web.mvc.maju_back.chat.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.persona.domain.PersonaStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;


public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    Optional<ChatRoom> findByPersonaId(Long personaId); // 페르소나 번호로 채팅방 찾기 (없으면 빈 값)

    /** A-02 첫 페이지. 삭제된 방·페르소나를 뺀 내 채팅방을 최근 활동 순으로 조회합니다. */
    List<ChatRoom> findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
            Long memberId,  Pageable pageable);

    /** 회원이 소유한 활성 페르소나의 살아 있는 방만 조회합니다. 조건 하나라도 어긋나면 빈 결과입니다. */
    @Query("""
            select r from ChatRoom r
            join r.persona p
            join p.member m
            where r.id = :roomId
              and r.status = 'ACTIVE'
              and r.deletedAt is null
              and m.id = :memberId
              and m.status = :memberStatus
              and m.deletedAt is null
              and p.status = :personaStatus
              and p.deletedAt is null
            """)
    Optional<ChatRoom> findAccessibleRoom(
            @Param("roomId") Long roomId,
            @Param("memberId") Long memberId,
            @Param("personaStatus") PersonaStatus personaStatus,
            @Param("memberStatus") MemberStatus memberStatus);

    /** A-02 다음 페이지. 커서(수정시각, 방번호)보다 오래된 방을 최근 활동 순으로 조회합니다. */
    @Query("""
            select r from ChatRoom r
            join r.persona p
            where p.member.id = :memberId
              and r.deletedAt is null
              and p.deletedAt is null
              and (r.updatedAt < :cursorUpdatedAt
                   or (r.updatedAt = :cursorUpdatedAt and r.id < :cursorId))
            order by r.updatedAt desc, r.id desc
            """)
    List<ChatRoom> findNextPage(
            @Param("memberId") Long memberId,
            @Param("cursorUpdatedAt") Instant cursorUpdatedAt,
            @Param("cursorId") Long cursorId,
            Pageable pageable);

    List<ChatRoom> findByPersonaMemberId(Long personaMemberId);

    /** A-03 상세 조회. 내 방이고 방·페르소나가 삭제되지 않았으면 찾습니다. 페르소나 상태(INACTIVE 등)는 따지지 않습니다. */
    Optional<ChatRoom> findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(
            Long roomId, Long memberId);


}