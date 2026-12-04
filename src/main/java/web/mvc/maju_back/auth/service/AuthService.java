package web.mvc.maju_back.auth.service;

import java.time.ZoneId;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.auth.dto.SignupRequest;
import web.mvc.maju_back.auth.dto.SignupResponse;
import web.mvc.maju_back.auth.exception.DuplicateEmailException;
import web.mvc.maju_back.auth.exception.InvalidTimezoneException;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String DEFAULT_EMAIL_UNIQUE_CONSTRAINT = "members_email_key";

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public SignupResponse signup(SignupRequest request) {
        if (!ZoneId.getAvailableZoneIds().contains(request.timezone())) {
            throw new InvalidTimezoneException();
        }
        if (memberRepository.existsByEmail(request.email())) {
            throw new DuplicateEmailException();
        }

        Member member = new Member(
                request.email(),
                passwordEncoder.encode(request.password()),
                request.nickname(),
                request.timezone()
        );

        try {
            return new SignupResponse(memberRepository.saveAndFlush(member).getId());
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
