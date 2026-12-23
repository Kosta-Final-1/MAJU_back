package web.mvc.maju_back.auth.service;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.security.oauth2.jwt.JwtEncodingException;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.auth.dto.LoginRequest;
import web.mvc.maju_back.auth.dto.LoginResponse;
import web.mvc.maju_back.auth.dto.SignupRequest;
import web.mvc.maju_back.auth.dto.SignupResponse;
import web.mvc.maju_back.auth.exception.DuplicateEmailException;
import web.mvc.maju_back.auth.exception.LoginFailedException;
import web.mvc.maju_back.common.logging.support.LoggingContext;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.email.service.EmailVerificationService;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.security.JwtTokenService;
import web.mvc.maju_back.security.MemberUserDetailsService.MemberPrincipal;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String DEFAULT_EMAIL_UNIQUE_CONSTRAINT = "members_email_key";

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenService jwtTokenService;
    private final EmailVerificationService emailVerificationService;

    public boolean isEmailAvailable(String email) {
        return memberRepository.isEmailAvailable(email);
    }

    /** 이메일과 비밀번호를 검증한 뒤 인증된 회원 ID로 Access Token을 발급합니다. */
    public LoginResponse login(LoginRequest request) {
        var authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.id(), request.password())
        );
        MemberPrincipal member = (MemberPrincipal) authentication.getPrincipal();
        try {
            LoginResponse response = jwtTokenService.issueAccessToken(member);
            LoggingContext.identify(member.getMemberId().toString());
            return response;
        } catch (DataAccessException | TransactionException | JwtEncodingException | IllegalStateException failure) {
            throw new LoginFailedException(failure);
        }
    }

    /** 가입 정보를 확인하고 비밀번호를 해싱해 새 회원을 저장합니다. */
    @Transactional
    public SignupResponse signup(SignupRequest request) {
        if (!isEmailAvailable(request.email())) {
            throw new DuplicateEmailException();
        }

        emailVerificationService.consume(request.email(), request.verificationToken());
        Member member = new Member(
                request.email(),
                passwordEncoder.encode(request.password()),
                request.nickname()
        );

        return new SignupResponse(saveMember(member).getId());
    }

    /** INSERT를 즉시 실행해 동시 가입에서 발생한 이메일 중복도 같은 오류로 처리합니다. */
    private Member saveMember(Member member) {
        try {
            return memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException exception) {
            if (exception.getCause() instanceof ConstraintViolationException violation
                    && (Member.EMAIL_UNIQUE_CONSTRAINT.equals(violation.getConstraintName())
                            || DEFAULT_EMAIL_UNIQUE_CONSTRAINT.equals(violation.getConstraintName()))) {
                throw new DuplicateEmailException();
            }
            throw exception;
        }
    }
}
