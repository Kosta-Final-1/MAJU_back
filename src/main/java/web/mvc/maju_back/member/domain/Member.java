package web.mvc.maju_back.member.domain;

import java.time.Instant;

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
                @CheckConstraint(name = "members_role_check", constraint = "role = 'USER'"),
                @CheckConstraint(name = "members_status_check", constraint = "status IN ('ACTIVE', 'WITHDRAWN')"),
                @CheckConstraint(name = "ck_members_nickname_length", constraint = "char_length(nickname) BETWEEN 4 AND 15")
        }
)
@Getter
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

    @Column(name = "profile_image_key")
    private String profileImageKey;

    @Column(nullable = false)
    private String timezone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MemberRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MemberStatus status;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Member() {
    }

    public Member(String email, String passwordHash, String nickname, String timezone) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.nickname = nickname;
        this.timezone = timezone;
        this.role = MemberRole.USER;
        this.status = MemberStatus.ACTIVE;
    }

    /** 요청에서 생략한 필드의 기존 값을 유지합니다. */
    public void updateProfile(String nickname, String timezone) {
        if (nickname != null) {
            this.nickname = nickname;
        }
        if (timezone != null) {
            this.timezone = timezone;
        }
    }

    public void changeProfileImage(String profileImageKey) {
        this.profileImageKey = profileImageKey;
    }

    public void withdraw(Instant withdrawnAt) {
        this.status = MemberStatus.WITHDRAWN;
        this.deletedAt = withdrawnAt;
    }
}
