package web.mvc.maju_back.auth.service;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import web.mvc.maju_back.auth.dto.SignupRequest;
import web.mvc.maju_back.auth.exception.DuplicateEmailException;
import web.mvc.maju_back.email.service.EmailVerificationService;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.security.JwtTokenService;

class AuthServiceTest {

    private final MemberRepository repository = mock(MemberRepository.class);
    private final AuthService authService = new AuthService(
            repository,
            mock(PasswordEncoder.class),
            mock(AuthenticationManager.class),
            mock(JwtTokenService.class),
            mock(EmailVerificationService.class)
    );
    private final SignupRequest request =
            new SignupRequest("member@example.com", "test1234", "member", "a".repeat(43));

    @ParameterizedTest
    @ValueSource(strings = {Member.EMAIL_UNIQUE_CONSTRAINT, "members_email_key"})
    void handlesEmailConflictAfterPrecheck(String constraintName) {
        failInsert(constraintName);

        assertThrows(DuplicateEmailException.class, () -> authService.signup(request));
    }

    @Test
    void propagatesUnrelatedConstraintViolation() {
        var failure = failInsert("ck_members_nickname_length");

        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> authService.signup(request)));
    }

    private DataIntegrityViolationException failInsert(String constraintName) {
        when(repository.isEmailAvailable(request.email())).thenReturn(true);
        var violation = mock(ConstraintViolationException.class);
        when(violation.getConstraintName()).thenReturn(constraintName);
        var failure = new DataIntegrityViolationException("Insert failed", violation);
        when(repository.saveAndFlush(any(Member.class))).thenThrow(failure);
        return failure;
    }
}
