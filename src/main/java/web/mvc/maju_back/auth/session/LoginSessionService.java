package web.mvc.maju_back.auth.session;

import java.time.Instant;
import java.util.UUID;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.auth.exception.InvalidSessionException;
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
        UUID sessionId = UUID.randomUUID();
        loginSessionRepository.save(sessionId, memberId, issuedAt, expiresAt);

        // 토큰 발급을 포함한 DB 트랜잭션이 실패하면 새 Redis 세션을 정리합니다.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    loginSessionRepository.revoke(sessionId, memberId);
                }
            }
        });
        return sessionId;
    }

    /** 회원과 세션 ID가 일치하며 만료되거나 종료되지 않았는지 확인합니다. */
    public boolean isActive(UUID sessionId, Long memberId) {
        return loginSessionRepository.isActive(sessionId, memberId);
    }

    /** 로그아웃과 동일한 회원 행을 잠근 뒤 Redis 세션의 상태를 확인합니다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void requireActiveForUpdate(UUID sessionId, Long memberId) {
        memberRepository.findCurrentPasswordHashForUpdate(memberId)
                .orElseThrow(InvalidSessionException::new);
        if (!loginSessionRepository.isActive(sessionId, memberId)) {
            throw new InvalidSessionException();
        }
    }

    /** 요청에 사용된 로그인 세션만 종료합니다. */
    @Transactional
    public void revoke(UUID sessionId) {
        loginSessionRepository.findMemberId(sessionId).ifPresent(memberId -> {
            // 비밀번호 변경 및 탈퇴와 같은 회원 행 잠금을 사용합니다.
            memberRepository.findCurrentPasswordHashForUpdate(memberId);
            loginSessionRepository.revoke(sessionId, memberId);
        });
    }

    /** 회원 탈퇴와 같은 트랜잭션에서 로그인 세션을 모두 폐기합니다. */
    @Transactional
    public void revokeAll(Long memberId, Instant revokedAt) {
        loginSessionRepository.revokeAll(memberId);
    }

    /** 비밀번호 변경 요청에 사용된 세션을 제외한 로그인 세션을 폐기합니다. */
    @Transactional
    public void revokeOthers(Long memberId, UUID currentSessionId) {
        loginSessionRepository.revokeOthers(memberId, currentSessionId);
    }
}
