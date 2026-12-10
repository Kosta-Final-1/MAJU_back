package web.mvc.maju_back.persona.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CheckConstraint;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import web.mvc.maju_back.common.domain.BaseTimeEntity;
import web.mvc.maju_back.member.domain.Member;

@Entity
@Table(
        name = "personas",
        schema = "public",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_personas_persona_info_id",
                        columnNames = "persona_info_id"),
                @UniqueConstraint(
                        name = "uq_personas_member_id_idempotency_key",
                        columnNames = {"member_id", "idempotency_key"})
        },
        check = @CheckConstraint(
                name = "ck_personas_status",
                constraint = "status IN ('DRAFT', 'ACTIVE', 'INACTIVE')")
)
@Getter
public class Persona extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @OneToOne(fetch = FetchType.LAZY, optional = false, cascade = CascadeType.PERSIST)
    @JoinColumn(name = "persona_info_id", nullable = false)
    private PersonaInfo personaInfo;

    @Column(name = "image_id")
    private UUID imageId;

    @Column(name = "idempotency_key")
    private UUID idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PersonaStatus status;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Persona() {
    }

    private Persona(Member member, PersonaInfo personaInfo, UUID idempotencyKey) {
        this.member = member;
        this.personaInfo = personaInfo;
        this.idempotencyKey = idempotencyKey;
        this.status = PersonaStatus.DRAFT;
    }

    /**
     * 새 페르소나는 저장 완료 전까지 항상 DRAFT 상태로 시작
     * idempotencyKey는 응답 유실 후 재시도를 같은 작업으로 식별하는 값이며, 헤더가 없으면 null
     */
    public static Persona create(Member member, PersonaInfo personaInfo, UUID idempotencyKey) {
        return new Persona(member, personaInfo, idempotencyKey);
    }
}
