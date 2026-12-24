package web.mvc.maju_back.auth.service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.CannotAcquireLockException;
import web.mvc.maju_back.auth.session.AuthMemberLock;
import web.mvc.maju_back.common.mail.MailDeliveryException;
import org.springframework.security.crypto.password.PasswordEncoder;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.common.mail.MailService;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;
import web.mvc.maju_back.email.support.VerificationCodeGenerator;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static web.mvc.maju_back.email.repository.EmailVerificationRepository.Confirmation.*;
import static web.mvc.maju_back.member.domain.MemberStatus.ACTIVE;

class PasswordResetServiceTest {
    private final EmailVerificationRepository codes = mock();
    private final MemberRepository members = mock();
    private final MailService mail = mock();
    private final PasswordEncoder encoder = mock();
    private final LoginSessionService sessions = mock();
    private final VerificationCodeGenerator generator = new VerificationCodeGenerator(
            java.util.Base64.getEncoder().encodeToString(new byte[32]));
    private final AuthMemberLock lock = mock();
    private long nanos;
    private final PasswordResetService service = new PasswordResetService(
            codes, members, generator, mail, encoder, sessions, lock, () -> nanos);
    private final String email = "member@example.com";
    private final UUID id = UUID.randomUUID();
    private final Member member = mock();

    @Test
    void unknownAddressGetsSameLimitsWithoutMail() {
        when(codes.countIpRequest("ip")).thenReturn(Duration.ZERO);
        when(codes.tryIssue(eq(email), eq("ip"), any(), anyString())).thenReturn(Duration.ZERO);
        assertThat(service.issue(email, "ip").expiresInSeconds()).isEqualTo(300);
        verifyNoInteractions(mail);
    }

    private void registered() {
        var snapshot = mock(MemberRepository.ResetCredentials.class);
        when(snapshot.getId()).thenReturn(7L);
        when(snapshot.getPasswordHash()).thenReturn("old");
        when(members.findCredentialsByEmailAndStatusAndDeletedAtIsNull(email, ACTIVE))
                .thenReturn(Optional.of(snapshot));
        when(member.getId()).thenReturn(7L);
        when(member.getEmail()).thenReturn(email);
        when(member.getPasswordHash()).thenReturn("old");
        when(lock.activeMember(7L)).thenReturn(Optional.of(member));
    }

    private void prepareIssue() {
        registered();
        when(codes.countIpRequest("ip")).thenReturn(Duration.ZERO);
        when(codes.tryIssue(eq(email), eq("ip"), any(), anyString())).thenReturn(Duration.ZERO);
    }

    @Test
    void mailFailureDiscardsOnlyThisCodeAndReturnsSuccess() {
        prepareIssue();
        doThrow(new MailDeliveryException()).when(mail).sendNotice(eq(email), any(), any(), any(), any());
        var response = service.issue(email, "ip");
        assertThat(response.expiresInSeconds()).isEqualTo(300);
        assertThat(response.resendAfterSeconds()).isEqualTo(60);
        verify(codes).discardResetCode(email, response.verificationId());
        verify(codes, never()).cancelIssue(any(), any());
    }

    @Test
    void subtractsDeliveryTimeAndRejectsExpiredCode() {
        prepareIssue();
        doAnswer(call -> {
            nanos += Duration.ofSeconds(70).toNanos();
            return null;
        }).doAnswer(call -> {
            nanos += Duration.ofMinutes(5).toNanos();
            return null;
        }).when(mail).sendNotice(eq(email), any(), any(), any(), any());
        var response = service.issue(email, "ip");
        assertThat(response.expiresInSeconds()).isEqualTo(230);
        assertThat(response.resendAfterSeconds()).isZero();
        assertThatThrownBy(() -> service.issue(email, "ip")).hasMessage("VERIFICATION_EXPIRED");
    }

    private void verified() {
        registered();
        when(codes.checkResetCode(email, id, generator.hmac("password-reset:7:old", id, "012345")))
                .thenReturn(VERIFIED);
    }

    private void reset() {
        service.reset(email, id, "012345", "new123");
    }

    @Test
    void verifiedCodeChangesPasswordAndRevokesEverySession() {
        verified();
        String digest = generator.hmac("password-reset:7:old", id, "012345");
        when(codes.consumeResetCode(email, id, digest)).thenReturn(VERIFIED);
        when(encoder.encode("new123")).thenReturn("encoded");
        reset();
        var order = inOrder(codes, lock, member, members, sessions);
        order.verify(codes).checkResetCode(email, id, digest);
        order.verify(lock).activeMember(7L);
        order.verify(codes).consumeResetCode(email, id, digest);
        order.verify(member).updatePasswordHash("encoded");
        order.verify(members).flush();
        order.verify(sessions).revokeAllForLockedMember(7L);
    }

    @Test
    void wrongOrExpiredCodeNeverLocksMember() {
        registered();
        when(codes.checkResetCode(eq(email), eq(id), anyString())).thenReturn(INVALID, EXPIRED);
        assertThatThrownBy(this::reset).hasMessage("INVALID_VERIFICATION_CODE");
        assertThatThrownBy(this::reset).hasMessage("VERIFICATION_EXPIRED");
        verifyNoInteractions(lock, encoder, sessions);
        verify(codes, never()).consumeResetCode(any(), any(), any());
    }

    @Test
    void lockTimeoutPreservesCodeForRetry() {
        verified();
        when(lock.activeMember(7L)).thenThrow(new CannotAcquireLockException("timeout"));
        assertThatThrownBy(this::reset).isInstanceOf(CannotAcquireLockException.class);
        verify(codes, never()).consumeResetCode(any(), any(), any());
        verifyNoInteractions(encoder, sessions);
    }

    @Test
    void passwordChangedWhileWaitingCannotBeOverwritten() {
        verified();
        when(member.getPasswordHash()).thenReturn("changed");
        assertThatThrownBy(this::reset).hasMessage("INVALID_VERIFICATION_CODE");
        verifyNoInteractions(encoder, sessions);
    }

    @Test
    void codeConsumedWhileWaitingCannotBeReused() {
        verified();
        when(codes.consumeResetCode(eq(email), eq(id), anyString())).thenReturn(EXPIRED);
        assertThatThrownBy(this::reset).hasMessage("VERIFICATION_EXPIRED");
        verifyNoInteractions(encoder, sessions);
    }
}
