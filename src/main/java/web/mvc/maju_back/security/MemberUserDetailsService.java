package web.mvc.maju_back.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;

@Service
@RequiredArgsConstructor
public class MemberUserDetailsService implements UserDetailsService {

    private final MemberRepository memberRepository;

    /** 로그인 이메일로 활성 회원을 조회해 Spring Security 인증 정보를 구성합니다. */
    @Override
    @Transactional(readOnly = true)
    public MemberPrincipal loadUserByUsername(String email) {
        return memberRepository.findByEmailAndStatusAndDeletedAtIsNull(email, MemberStatus.ACTIVE)
                .map(MemberPrincipal::new)
                .orElseThrow(() -> new UsernameNotFoundException("Member unavailable"));
    }

    public static final class MemberPrincipal extends User {

        private final Long memberId;
        private final byte[] passwordFingerprint;

        private MemberPrincipal(Member member) {
            super(member.getEmail(), member.getPasswordHash(), List.of());
            this.memberId = member.getId();
            this.passwordFingerprint = fingerprint(member.getPasswordHash());
        }

        public Long getMemberId() {
            return memberId;
        }

        /** Spring Security가 자격 증명을 지운 뒤에도 검증한 해시가 최신인지 확인합니다. */
        public boolean hasCurrentPasswordHash(String currentHash) {
            return MessageDigest.isEqual(passwordFingerprint, fingerprint(currentHash));
        }

        private static byte[] fingerprint(String passwordHash) {
            try {
                return MessageDigest.getInstance("SHA-256").digest(passwordHash.getBytes(StandardCharsets.UTF_8));
            } catch (NoSuchAlgorithmException exception) {
                throw new IllegalStateException("SHA-256 is unavailable", exception);
            }
        }
    }
}
