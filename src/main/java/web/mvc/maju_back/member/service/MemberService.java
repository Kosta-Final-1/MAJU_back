package web.mvc.maju_back.member.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;

@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final LoginSessionService loginSessionService;

    /** 회원을 소프트 삭제하고 해당 계정의 모든 로그인 세션을 종료합니다. */
    @Transactional
    public void withdraw(Long memberId) {
        memberRepository.findByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .ifPresent(member -> {
                    Instant withdrawnAt = Instant.now();
                    member.withdraw(withdrawnAt);
                    loginSessionService.revokeAll(memberId, withdrawnAt);
                });
    }
}
