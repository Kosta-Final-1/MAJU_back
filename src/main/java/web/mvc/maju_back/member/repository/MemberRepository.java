package web.mvc.maju_back.member.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import web.mvc.maju_back.member.domain.Member;

public interface MemberRepository extends JpaRepository<Member, Long> {

    boolean existsByEmail(String email);
}
