package web.mvc.maju_back.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;

public interface MemberRepository extends JpaRepository<Member, Long> {

    boolean existsByEmailAndStatusAndDeletedAtIsNull(String email, MemberStatus status);

    /** 로그인 중 비밀번호 변경과 탈퇴가 끼어들지 않도록 회원 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Member> findForUpdateByEmailAndStatusAndDeletedAtIsNull(String email, MemberStatus status);

    Optional<Member> findByIdAndStatusAndDeletedAtIsNull(Long id, MemberStatus status);

    /** 프로필 수정, 세션 발급, 탈퇴를 같은 회원 행 잠금으로 직렬화합니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Member> findForUpdateByIdAndStatusAndDeletedAtIsNull(Long id, MemberStatus status);
}
