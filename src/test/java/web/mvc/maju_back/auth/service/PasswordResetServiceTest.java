package web.mvc.maju_back.auth.service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.common.mail.MailService;
import web.mvc.maju_back.email.exception.EmailVerificationException;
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
    private final PasswordResetService service = new PasswordResetService(
            codes, members, generator, mail, encoder, sessions);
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

    @Test
    void verifiedCodeChangesPasswordAndRevokesEverySession() {
        when(member.getId()).thenReturn(7L);
        when(member.getPasswordHash()).thenReturn("old");
        when(members.findForUpdateByEmailAndStatusAndDeletedAtIsNull(email, ACTIVE)).thenReturn(Optional.of(member));
        when(codes.consumeResetCode(email, id, generator.hmac("password-reset:7:old", id, "012345")))
                .thenReturn(VERIFIED);
        when(encoder.encode("new123")).thenReturn("encoded");
        service.reset(email, id, "012345", "new123");
        var order = inOrder(member, members, sessions);
        order.verify(member).updatePasswordHash("encoded");
        order.verify(members).flush();
        order.verify(sessions).revokeAllForLockedMember(7L);
    }

    @Test
    void wrongOrExpiredCodeCannotChangePassword() {
        when(members.findForUpdateByEmailAndStatusAndDeletedAtIsNull(email, ACTIVE)).thenReturn(Optional.of(member));
        when(codes.consumeResetCode(eq(email), eq(id), anyString())).thenReturn(INVALID, EXPIRED);
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> service.reset(email, id, "000000", "new123"))
                    .isInstanceOf(EmailVerificationException.class);
        }
        verifyNoInteractions(encoder, sessions);
        verify(member, never()).updatePasswordHash(any());
    }
}
