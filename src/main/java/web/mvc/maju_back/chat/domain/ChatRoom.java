package web.mvc.maju_back.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import web.mvc.maju_back.common.domain.BaseTimeEntity;
import web.mvc.maju_back.persona.domain.Persona;

import java.time.Instant;

@Entity
@Table(name = "chat_rooms")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatRoom extends BaseTimeEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name="status", nullable = false)
    private String status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "persona_id", nullable = false)
    private Persona persona;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "background_image_id")
    private Long backgroundImageId;

    @Builder
    public ChatRoom(Persona persona) {
        this.persona = persona;
        this.status = "ACTIVE";
        this.deletedAt = null;
    }

    /** 대화방 배경 이미지를 바꿉니다. null이면 기본 배경으로 돌아갑니다. */
    public void changeBackground(Long backgroundImageId) {
        this.backgroundImageId = backgroundImageId;
    }

    /** 방의 컬럼이 바뀌지 않는 변경(응답 선택 등)도 최근 활동으로 남깁니다. */
    public void recordActivity(Instant activeAt) {
        markUpdated(activeAt);
    }

}
