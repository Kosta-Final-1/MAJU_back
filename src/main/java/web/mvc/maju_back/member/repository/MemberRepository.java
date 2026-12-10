package web.mvc.maju_back.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;

public interface MemberRepository extends JpaRepository<Member, Long> {

    boolean existsByEmail(String email);

    /** 이메일과 상태가 일치하고 삭제 시각이 없는 회원을 조회합니다. */
    Optional<Member> findByEmailAndStatusAndDeletedAtIsNull(String email, MemberStatus status);

    Optional<Member> findByIdAndStatusAndDeletedAtIsNull(Long id, MemberStatus status);

    /** 프로필 수정, 세션 발급, 탈퇴를 같은 회원 행 잠금으로 직렬화합니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Member> findForUpdateByIdAndStatusAndDeletedAtIsNull(Long id, MemberStatus status);
}
