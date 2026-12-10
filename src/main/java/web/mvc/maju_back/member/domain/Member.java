package web.mvc.maju_back.member.domain;

import java.time.Instant;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import web.mvc.maju_back.common.domain.BaseTimeEntity;

@Entity
@Table(
        name = "members",
        schema = "public",
        uniqueConstraints = @UniqueConstraint(name = Member.EMAIL_UNIQUE_CONSTRAINT, columnNames = "email"),
        check = {
                @CheckConstraint(name = "members_role_check", constraint = "role IN ('USER', 'ADMIN')"),
                @CheckConstraint(name = "members_status_check", constraint = "status IN ('ACTIVE', 'DRAWN')"),
                @CheckConstraint(name = "ck_members_nickname_length", constraint = "char_length(nickname) BETWEEN 2 AND 15")
        }
)
@Getter
@AttributeOverrides({
        @AttributeOverride(name = "createdAt", column = @Column(name = "create_at", nullable = false, updatable = false)),
        @AttributeOverride(name = "updatedAt", column = @Column(name = "update_at", nullable = false))
})
public class Member extends BaseTimeEntity {

    public static final String EMAIL_UNIQUE_CONSTRAINT = "uq_members_email";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 15)
    private String nickname;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MemberRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MemberStatus status;

    @Column(name = "delete_at")
    private Instant deletedAt;

    protected Member() {
    }

    public Member(String email, String passwordHash, String nickname) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
        this.role = MemberRole.USER;
        this.status = MemberStatus.ACTIVE;
    }

    public void updateNickname(String nickname) {
        this.nickname = nickname;
    }

    /** 탈퇴 상태와 삭제 시각을 함께 기록합니다. */
    public void withdraw(Instant withdrawnAt) {
        this.status = MemberStatus.DRAWN;
        this.deletedAt = withdrawnAt;
    }
}
