package web.mvc.maju_back.auth.session;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JpaLoginSessionRepository extends JpaRepository<LoginSession, UUID> {

    boolean existsByIdAndMemberIdAndRevokedAtIsNullAndExpiresAtAfter(UUID id, Long memberId, Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT session FROM LoginSession session WHERE session.id = :id AND session.memberId = :memberId")
    Optional<LoginSession> findForUpdate(@Param("id") UUID id, @Param("memberId") Long memberId);

    @Modifying
    @Query("""
            UPDATE LoginSession session SET session.revokedAt = :revokedAt
            WHERE session.id = :id AND session.revokedAt IS NULL
            """)
    void revoke(@Param("id") UUID id, @Param("revokedAt") Instant revokedAt);

    @Modifying
    @Query("""
            UPDATE LoginSession session SET session.revokedAt = :revokedAt
            WHERE session.memberId = :memberId AND session.revokedAt IS NULL
            """)
    void revokeAll(@Param("memberId") Long memberId, @Param("revokedAt") Instant revokedAt);

    @Modifying
    @Query("""
            UPDATE LoginSession session SET session.revokedAt = :revokedAt
            WHERE session.memberId = :memberId
                AND session.id <> :currentSessionId AND session.revokedAt IS NULL
            """)
    void revokeOthers(
            @Param("memberId") Long memberId,
            @Param("currentSessionId") UUID currentSessionId,
            @Param("revokedAt") Instant revokedAt
    );
}
