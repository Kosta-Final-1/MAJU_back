package web.mvc.maju_back.email.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

import web.mvc.maju_back.email.dto.EmailVerificationResponse;
import web.mvc.maju_back.auth.exception.DuplicateEmailException;
import web.mvc.maju_back.email.exception.EmailVerificationException;
import web.mvc.maju_back.email.repository.EmailVerificationRepository;
import web.mvc.maju_back.member.repository.MemberRepository;

import static web.mvc.maju_back.email.exception.EmailVerificationException.Reason.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class SignupEmailService {
    private final EmailVerificationRepository repository;
    private final MemberRepository members;
    private final EmailVerificationService verification;

    public EmailVerificationResponse requestSignupCode(String email, String ip) {
        try {
            var wait = repository.countIpRequest(ip);
            if (wait.isPositive()) {
                throw new EmailVerificationException(VERIFICATION_RATE_LIMITED, wait);
            }
            if (!members.isEmailAvailable(email)) {
                throw new DuplicateEmailException();
            }
        } catch (DataAccessException failure) {
            log.warn("Signup precheck failed errorType={}", failure.getClass().getSimpleName());
            throw new EmailVerificationException(VERIFICATION_UNAVAILABLE);
        }
        return verification.issue(email, ip);
    }
}
