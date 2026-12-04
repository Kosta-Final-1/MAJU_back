package web.mvc.maju_back.member.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;

public interface MemberRepository extends JpaRepository<Member, Long> {

    boolean existsByEmail(String email);

    Optional<Member> findByEmailAndStatusAndDeletedAtIsNull(String email, MemberStatus status);
}
