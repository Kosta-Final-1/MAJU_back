package web.mvc.maju_back.member.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.auth.exception.InvalidSessionException;
import web.mvc.maju_back.auth.session.AuthMemberLock;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.dto.MemberPasswordChangeRequest;
import web.mvc.maju_back.member.dto.MemberResponse;
import web.mvc.maju_back.member.dto.MemberUpdateRequest;
import web.mvc.maju_back.member.repository.MemberRepository;

@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final AuthMemberLock memberLock;
    private final LoginSessionService loginSessionService;
    private final PasswordEncoder passwordEncoder;

    /** 인증된 회원의 조회용 정보를 반환합니다. */
    @Transactional(readOnly = true)
    public Optional<MemberResponse> getMe(Long memberId) {
        return memberRepository.findByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .map(MemberResponse::from);
    }

    /** 수정 내용을 DB에 반영한 뒤 감사 필드까지 포함한 최신 회원 정보를 반환합니다. */
    @Transactional
    public Optional<MemberResponse> updateMe(Long memberId, UUID currentSessionId, MemberUpdateRequest request) {
        return memberLock.activeMember(memberId)
                .map(member -> {
                    loginSessionService.requireActiveForLockedMember(currentSessionId, memberId);
                    if (request.nickname() != null) {
                        member.updateNickname(request.nickname());
                    }
                    if (request.birthday() != null) {
                        member.updateBirthday(request.birthday());
                    }
                    // 응답에 자동 갱신된 updatedAt을 담기 위해 먼저 반영합니다.
                    memberRepository.flush();
                    return MemberResponse.from(member);
                });
    }

    @Transactional
    public void changePassword(Long memberId, UUID currentSessionId, MemberPasswordChangeRequest request) {
        var member = memberLock.activeMember(memberId)
                .orElseThrow(InvalidSessionException::new);
        if (!passwordEncoder.matches(request.currentPassword(), member.getPasswordHash())) {
            throw new BadCredentialsException("Incorrect current password");
        }
        String newPasswordHash = passwordEncoder.encode(request.newPassword());
        loginSessionService.requireActiveForLockedMember(currentSessionId, memberId);
        member.updatePasswordHash(newPasswordHash);
        // Redis 세션 폐기 전에 SQL UPDATE를 실행해 DB 오류를 먼저 확인합니다.
        memberRepository.flush();
        loginSessionService.revokeOthersForLockedMember(memberId, currentSessionId);
    }

    /** 회원을 소프트 삭제하고 해당 계정의 모든 로그인 세션을 종료합니다. */
    @Transactional
    public void withdraw(Long memberId, UUID currentSessionId) {
        memberLock.activeMember(memberId)
                .ifPresent(member -> {
                    loginSessionService.requireActiveForLockedMember(currentSessionId, memberId);
                    Instant withdrawnAt = Instant.now();
                    member.withdraw(withdrawnAt);
                    // 회원 탈퇴 SQL을 먼저 실행한 뒤 Redis 세션을 폐기합니다.
                    memberRepository.flush();
                    loginSessionService.revokeAllForLockedMember(memberId);
                });
    }
}
