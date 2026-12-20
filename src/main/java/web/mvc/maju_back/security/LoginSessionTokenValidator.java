package web.mvc.maju_back.security;

import java.util.UUID;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.auth.exception.SessionStoreUnavailableException;
import web.mvc.maju_back.auth.session.LoginSessionService;

@Component
@RequiredArgsConstructor
public class LoginSessionTokenValidator implements OAuth2TokenValidator<Jwt> {

    private static final OAuth2Error INVALID_SESSION = new OAuth2Error("invalid_token");

    private final LoginSessionService loginSessionService;
    private final OAuth2TokenValidator<Jwt> claimsValidator =
            JwtValidators.createDefaultWithIssuer(JwtTokenService.ISSUER);

    /** 기본 JWT 검증을 통과한 토큰에 대해 로그인 세션이 활성 상태인지 확인합니다. */
    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        var claimsResult = claimsValidator.validate(jwt);
        if (claimsResult.hasErrors()) {
            return claimsResult;
        }

        String sessionId = jwt.getClaimAsString(JwtTokenService.SESSION_ID_CLAIM);
        String memberId = jwt.getSubject();
        if (sessionId == null || memberId == null || jwt.getExpiresAt() == null) {
            return OAuth2TokenValidatorResult.failure(INVALID_SESSION);
        }

        UUID parsedSessionId;
        Long parsedMemberId;
        try {
            parsedSessionId = UUID.fromString(sessionId);
            parsedMemberId = Long.valueOf(memberId);
        } catch (IllegalArgumentException exception) {
            return OAuth2TokenValidatorResult.failure(INVALID_SESSION);
        }

        try {
            return loginSessionService.isActive(parsedSessionId, parsedMemberId)
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(INVALID_SESSION);
        } catch (SessionStoreUnavailableException failure) {
            throw new OAuth2AuthenticationException(new OAuth2Error("temporarily_unavailable"), failure);
        }
    }
}
