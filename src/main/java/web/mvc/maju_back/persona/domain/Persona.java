package web.mvc.maju_back.persona.domain;

import java.time.Instant;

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
import org.hibernate.annotations.BatchSize;
import web.mvc.maju_back.common.domain.BaseTimeEntity;
import web.mvc.maju_back.member.domain.Member;

@Entity
@Table(
        name = "personas",
        schema = "public",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_personas_persona_info_id",
                columnNames = "persona_info_id"),
        check = @CheckConstraint(
                name = "ck_personas_status",
                constraint = "status IN ('DRAFT', 'ACTIVE', 'INACTIVE')")
)
@Getter
@BatchSize(size = 100) //기억 목록에서 여러 페르소나를 한 번에 가져온다
public class Persona extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    /** 상세정보는 이 페르소나에만 속하므로 페르소나 저장과 삭제에 상세정보의 생명주기를 연결합니다. */
    @OneToOne(fetch = FetchType.LAZY, optional = false, cascade = {CascadeType.PERSIST, CascadeType.REMOVE})
    @JoinColumn(name = "persona_info_id", nullable = false)
    private PersonaInfo personaInfo;

    @Column(name = "image_id")
    private Long imageId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PersonaStatus status;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Persona() {
    }

    private Persona(Member member, PersonaInfo personaInfo) {
        this.member = member;
        this.personaInfo = personaInfo;
        this.status = PersonaStatus.DRAFT;
    }

    /**
     * 새 페르소나는 저장 완료 전까지 항상 DRAFT 상태로 시작
     * */
    public static Persona create(Member member, PersonaInfo personaInfo) {
        return new Persona(member, personaInfo);
    }

    /** 기존 상세정보를 수정하고, 상세 필드만 바뀌어도 초안 보관 기간이 다시 계산되도록 수정 시각을 기록합니다. */
    public void updateDraft(PersonaInfo details, Instant updatedAt) {
        personaInfo.updateFrom(details);
        markUpdated(updatedAt);
    }

    /** 서비스에서 수정 가능한 초안임을 확인한 뒤 같은 레코드를 ACTIVE로 전환합니다. */
    public void activate() {
        status = PersonaStatus.ACTIVE;
    }

    /** 구독이 끝나 한도를 넘거나 사용자가 고르지 않은 페르소나를 잠시 끈다. */
    public void deactivate() {
        status = PersonaStatus.INACTIVE;
    }

    /** 이름·말투 같은 값은 다른 테이블에 있어서 고쳐도 수정 시각이 안 바뀐다. 그래서 직접 바꿔야 목록에서 방금 고친 페르소나가 맨 앞에 온다. */
    public void updateInfo(
            String name,
            String userCallName,
            String relationshipDescription,
            String personalityDescription,
            String speechStyle,
            String backgroundRules,
            Instant updatedAt
    ) {
        personaInfo.updatePartially(
                name, userCallName, relationshipDescription,
                personalityDescription, speechStyle, backgroundRules);
        markUpdated(updatedAt);
    }

    /** 프로필 사진을 바꾸거나(null이면 지움) 목록에서 방금 고친 페르소나가 앞에 오도록 수정 시각을 기록합니다. */
    public void changeImage(Long imageId, Instant updatedAt) {
        this.imageId = imageId;
        markUpdated(updatedAt);
    }

    /** 나중에 기록을 확인할 수 있게 행은 남기고 지운 시각만 적는다. 조회할 때는 지운 시각이 없는 것만 가져온다. */
    public void softDelete(Instant deletedAt) {
        this.deletedAt = deletedAt;
    }
}
