package web.mvc.maju_back.auth.session;

import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import web.mvc.maju_back.auth.exception.InvalidSessionException;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.security.MemberUserDetailsService.MemberPrincipal;

@Service
@RequiredArgsConstructor
@Slf4j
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
        try {
            loginSessionRepository.save(sessionId, memberId, issuedAt, expiresAt);
        } catch (DataAccessException exception) {
            // 응답 유실 등의 이유로 저장 결과를 알 수 없으면 세션 폐기를 시도합니다.
            cleanUpFailedSession(sessionId, memberId);
            throw exception;
        }

        // 토큰 발급을 포함한 DB 트랜잭션이 실패하면 새 Redis 세션을 정리합니다.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    cleanUpFailedSession(sessionId, memberId);
                }
            }
        });
        return sessionId;
    }

    /** 세션 생성 실패를 보상하고, 장애로 정리하지 못한 세션은 TTL로 만료됩니다. */
    private void cleanUpFailedSession(UUID sessionId, Long memberId) {
        try {
            loginSessionRepository.revoke(sessionId, memberId);
        } catch (RuntimeException exception) {
            log.error("Failed to clean up login session for member {}", memberId, exception);
        }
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
            memberRepository.findIdForUpdate(memberId);
            loginSessionRepository.revoke(sessionId, memberId);
        });
    }

    /** 회원 탈퇴와 같은 트랜잭션에서 로그인 세션을 모두 폐기합니다. */
    @Transactional
    public void revokeAll(Long memberId, Instant revokedAt) {
        memberRepository.findIdForUpdate(memberId);
        loginSessionRepository.revokeAll(memberId);
    }

    /** 비밀번호 변경 요청에 사용된 세션을 제외한 로그인 세션을 폐기합니다. */
    @Transactional
    public void revokeOthers(Long memberId, UUID currentSessionId) {
        memberRepository.findIdForUpdate(memberId)
                .orElseThrow(InvalidSessionException::new);
        loginSessionRepository.revokeOthers(memberId, currentSessionId);
    }
}
