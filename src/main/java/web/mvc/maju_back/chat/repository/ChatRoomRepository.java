package web.mvc.maju_back.chat.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.persona.domain.PersonaStatus;

import java.util.List;
import java.util.Optional;


public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    Optional<ChatRoom> findByPersonaId(Long personaId); // 페르소나 번호로 채팅방 찾기 (없으면 빈 값)

    // A-02: 내 채팅방 목록 (삭제된 방·페르소나 제외, 최근 활동 순)
    List<ChatRoom> findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
            Long memberId);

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

}