package web.mvc.maju_back.auth.session;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;

@Service
@RequiredArgsConstructor
public class LoginSessionService {

    private final LoginSessionRepository loginSessionRepository;
    private final MemberRepository memberRepository;

    /** 회원 행을 잠가 탈퇴와 신규 세션 발급이 동시에 처리되지 않도록 합니다. */
    @Transactional
    public UUID open(Long memberId, Instant issuedAt, Instant expiresAt) {
        memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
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

    /** 요청에 사용된 로그인 세션만 종료합니다. */
    @Transactional
    public void revoke(UUID sessionId) {
        loginSessionRepository.revoke(sessionId, Instant.now());
    }

    /** 회원 탈퇴나 비밀번호 변경과 같은 트랜잭션에서 로그인 세션을 모두 폐기합니다. */
    @Transactional
    public void revokeAll(Long memberId, Instant revokedAt) {
        loginSessionRepository.revokeAll(memberId, revokedAt);
    }
}
