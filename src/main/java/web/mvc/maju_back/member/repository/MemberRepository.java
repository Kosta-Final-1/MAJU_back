package web.mvc.maju_back.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;

public interface MemberRepository extends JpaRepository<Member, Long> {

    // 잠금 전 조회한 엔티티가 영속성 컨텍스트에 남지 않도록 필요한 열만 읽는다.
    interface ResetCredentials {
        Long getId();
        String getPasswordHash();
    }

    Optional<ResetCredentials> findCredentialsByEmailAndStatusAndDeletedAtIsNull(String email, MemberStatus status);

    boolean existsByEmailAndStatusAndDeletedAtIsNull(String email, MemberStatus status);

    default boolean isEmailAvailable(String email) {
        return !existsByEmailAndStatusAndDeletedAtIsNull(email, MemberStatus.ACTIVE);
    }

    Optional<Member> findByEmailAndStatusAndDeletedAtIsNull(String email, MemberStatus status);

    /** 영속성 컨텍스트의 엔티티 대신 잠긴 DB 행에서 현재 비밀번호 해시를 읽습니다. */
    @Query(value = """
            SELECT password_hash FROM public.members
            WHERE id = :memberId AND status = 'ACTIVE' AND delete_at IS NULL
            FOR UPDATE
            """, nativeQuery = true)
    Optional<String> findCurrentPasswordHashForUpdate(@Param("memberId") Long memberId);

    /** 회원 상태와 관계없이 세션 폐기 작업에 필요한 회원 행 잠금을 얻습니다. */
    @Query(value = """
            SELECT id FROM public.members
            WHERE id = :memberId
            FOR UPDATE
            """, nativeQuery = true)
    Optional<Long> findIdForUpdate(@Param("memberId") Long memberId);

    Optional<Member> findByIdAndStatusAndDeletedAtIsNull(Long id, MemberStatus status);

    /** 프로필 수정, 세션 발급, 탈퇴를 같은 회원 행 잠금으로 직렬화합니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Member> findForUpdateByIdAndStatusAndDeletedAtIsNull(Long id, MemberStatus status);
}
