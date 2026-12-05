package web.mvc.maju_back.security;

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

        private MemberPrincipal(Member member) {
            super(member.getEmail(), member.getPasswordHash(), List.of());
            this.memberId = member.getId();
        }

        public Long getMemberId() {
            return memberId;
        }
    }
}
