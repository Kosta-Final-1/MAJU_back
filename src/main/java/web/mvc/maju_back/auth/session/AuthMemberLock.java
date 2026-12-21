package web.mvc.maju_back.auth.session;

import java.time.Duration;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;

/** 인증 및 회원 변경 요청에서만 현재 트랜잭션의 회원 행 잠금 대기 시간을 제한합니다. */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class AuthMemberLock {

    private final MemberRepository members;
    private final JdbcTemplate jdbc;
    private final long timeoutMillis;

    public AuthMemberLock(MemberRepository members, JdbcTemplate jdbc,
            @Value("${app.security.auth-lock-timeout:3s}") Duration timeout) {
        this.members = members;
        this.jdbc = jdbc;
        this.timeoutMillis = timeout.toMillis();
        if (timeoutMillis < 1 || timeoutMillis > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid auth lock timeout");
        }
    }

    public Optional<Member> activeMember(Long memberId) {
        limitWait();
        return members.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE);
    }

    public Optional<String> currentPasswordHash(Long memberId) {
        limitWait();
        return members.findCurrentPasswordHashForUpdate(memberId);
    }

    public void forRevocation(Long memberId) {
        limitWait();
        members.findIdForUpdate(memberId);
    }

    private void limitWait() {
        jdbc.execute((ConnectionCallback<Void>) connection -> {
            // SET LOCAL은 커밋/롤백 시 사라져 풀의 다음 사용자에게 영향을 주지 않습니다.
            if ("PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())) {
                try (var statement = connection.createStatement()) {
                    statement.execute("SET LOCAL lock_timeout = '" + timeoutMillis + "ms'");
                }
            }
            return null;
        });
    }
}
