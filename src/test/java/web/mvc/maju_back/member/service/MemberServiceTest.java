package web.mvc.maju_back.member.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.dto.MemberPasswordChangeRequest;
import web.mvc.maju_back.member.repository.MemberRepository;

class MemberServiceTest {

    private static final Long MEMBER_ID = 1L;

    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final LoginSessionService loginSessionService = mock(LoginSessionService.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final MemberService memberService =
            new MemberService(memberRepository, loginSessionService, passwordEncoder);

    private final DataIntegrityViolationException flushFailure =
            new DataIntegrityViolationException("Member update failed");

    @BeforeEach
    void setUp() {
        Member member = new Member("member@example.com", "old-hash", "Member");
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(MEMBER_ID, MemberStatus.ACTIVE))
                .thenReturn(Optional.of(member));
        doThrow(flushFailure).when(memberRepository).flush();
    }

    @Test
    void passwordChangeDoesNotRevokeOtherSessionsWhenDatabaseFlushFails() {
        UUID currentSessionId = UUID.randomUUID();
        MemberPasswordChangeRequest request = new MemberPasswordChangeRequest("old-password", "new-password");
        when(passwordEncoder.matches(request.currentPassword(), "old-hash")).thenReturn(true);
        when(passwordEncoder.encode(request.newPassword())).thenReturn("new-hash");

        assertSame(flushFailure, assertThrows(DataIntegrityViolationException.class,
                () -> memberService.changePassword(MEMBER_ID, currentSessionId, request)));

        verify(loginSessionService).requireActiveForUpdate(currentSessionId, MEMBER_ID);
        verify(loginSessionService, never()).revokeOthers(MEMBER_ID, currentSessionId);
    }

    @Test
    void withdrawalDoesNotRevokeSessionsWhenDatabaseFlushFails() {
        assertSame(flushFailure, assertThrows(DataIntegrityViolationException.class,
                () -> memberService.withdraw(MEMBER_ID)));

        verify(loginSessionService, never()).revokeAll(eq(MEMBER_ID), any(Instant.class));
    }
}
