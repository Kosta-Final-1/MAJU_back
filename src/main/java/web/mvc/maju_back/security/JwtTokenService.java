package web.mvc.maju_back.security;

import java.time.Duration;
import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.auth.dto.LoginResponse;
import web.mvc.maju_back.auth.session.LoginSessionService;
import web.mvc.maju_back.security.MemberUserDetailsService.MemberPrincipal;

@Service
@RequiredArgsConstructor
public class JwtTokenService {

    public static final String SESSION_ID_CLAIM = "sid";
    static final String ISSUER = "maju-back";
    private static final Duration ACCESS_TOKEN_LIFETIME = Duration.ofMinutes(30);

    private final JwtEncoder jwtEncoder;
    private final LoginSessionService loginSessionService;

    /** 로그인 세션을 생성하고 그 세션에 연결된 30분 Access Token을 발급합니다. */
    @Transactional
    public LoginResponse issueAccessToken(MemberPrincipal member) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(ACCESS_TOKEN_LIFETIME);
        var sessionId = loginSessionService.open(member, now, expiresAt);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(member.getMemberId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(SESSION_ID_CLAIM, sessionId.toString())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new LoginResponse(token, "Bearer", ACCESS_TOKEN_LIFETIME.toSeconds());
    }
}
