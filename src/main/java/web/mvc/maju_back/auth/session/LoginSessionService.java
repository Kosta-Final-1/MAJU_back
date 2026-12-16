package web.mvc.maju_back.auth.session;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.security.MemberUserDetailsService.MemberPrincipal;

@Service
@RequiredArgsConstructor
public class LoginSessionService {

    private final LoginSessionRepository loginSessionRepository;
    private final MemberRepository memberRepository;

    /** 회원 행을 잠그고 검증했던 비밀번호가 여전히 최신일 때만 세션을 발급합니다. */
    @Transactional
    public UUID open(MemberPrincipal member, Instant issuedAt, Instant expiresAt) {
        Long memberId = member.getMemberId();
        memberRepository.findCurrentPasswordHashForUpdate(memberId)
                .filter(member::hasCurrentPasswordHash)
                .orElseThrow(() -> new BadCredentialsException("Member unavailable"));
        return loginSessionRepository.save(new LoginSession(memberId, issuedAt, expiresAt)).getId();
    }

    /** 회원과 세션 ID가 일치하며 만료되거나 종료되지 않았는지 확인합니다. */
    @Transactional(readOnly = true)
    public boolean isActive(UUID sessionId, Long memberId) {
        return loginSessionRepository.existsByIdAndMemberIdAndRevokedAtIsNullAndExpiresAtAfter(
                sessionId, memberId, Instant.now()
        );
    }

    /** 로그아웃과 같은 행을 잠그고, 잠금을 얻은 뒤 현재 세션의 상태를 확인합니다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireActiveForUpdate(UUID sessionId, Long memberId) {
        loginSessionRepository.findForUpdate(sessionId, memberId)
                .filter(session -> session.getRevokedAt() == null && session.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    /** 요청에 사용된 로그인 세션만 종료합니다. */
    @Transactional
    public void revoke(UUID sessionId) {
        loginSessionRepository.revoke(sessionId, Instant.now());
    }

    /** 회원 탈퇴와 같은 트랜잭션에서 로그인 세션을 모두 폐기합니다. */
    @Transactional
    public void revokeAll(Long memberId, Instant revokedAt) {
        loginSessionRepository.revokeAll(memberId, revokedAt);
    }

    /** 비밀번호 변경 요청에 사용된 세션을 제외한 로그인 세션을 폐기합니다. */
    @Transactional
    public void revokeOthers(Long memberId, UUID currentSessionId) {
        loginSessionRepository.revokeOthers(memberId, currentSessionId, Instant.now());
    }
}
