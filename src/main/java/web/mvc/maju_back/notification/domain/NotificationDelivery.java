package web.mvc.maju_back.notification.domain;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** 페르소나 이름으로 자동 발송한 알림 한 건이다. 보내기 전에 저장하고, 보내면 sentAt을 채운다. */
@Entity
@Table(name = "notification_deliveries", schema = "public")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationDelivery {

    private static final String MEMORY_PREFIX = "MEMORY:";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 발송 대상과 보낸 이름만 알면 돼서 엔티티 대신 ID만 둔다(PushDevice와 같은 방식).
    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "persona_id", nullable = false)
    private Long personaId;

    @Column(name = "occasion_key", nullable = false, length = 100)
    private String occasionKey;

    @Column(name = "occasion_date", nullable = false)
    private LocalDate occasionDate;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    // 비어 있으면 아직 못 보낸 알림이다. 다음 실행 때 다시 보낸다.
    @Column(name = "sent_at")
    private Instant sentAt;

    // 이 테이블은 updated_at이 없어 BaseTimeEntity를 상속하지 않고 생성 시각만 둔다.
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public NotificationDelivery(Long memberId, Long personaId, String occasionKey, LocalDate occasionDate,
                                String title, String content) {
        this.memberId = memberId;
        this.personaId = personaId;
        this.occasionKey = occasionKey;
        this.occasionDate = occasionDate;
        this.title = title;
        this.content = content;
    }

    /**
     * 기억으로 보내는 알림의 사유 키 예: MEMORY:12:MORNING
     * 하루 세 번 다른 문구로 보내서 시간대까지 붙여야 시간대마다 따로 중복을 막을 수 있다.
     * 기억 하나에 날짜가 여러 개여도 occasionDate로 구분된다.
     */
    public static String memoryKey(Long memoryInfoId, String slotName) {
        return MEMORY_PREFIX + memoryInfoId + ":" + slotName;
    }

    /**
     * 기억으로 보낸 알림이면 사유 키에서 기억 id를 꺼낸다. 다른 종류(예: 공휴일)면 null이다.
     * 재시도 전에 그 기억이 아직 보낼 대상인지 확인하는 데 쓴다.
     */
    public Long memoryInfoId() {
        if (!occasionKey.startsWith(MEMORY_PREFIX)) {
            return null;
        }
        String rest = occasionKey.substring(MEMORY_PREFIX.length());
        return Long.valueOf(rest.substring(0, rest.indexOf(':')));
    }

    /** FCM 발송에 성공했을 때 부른다. */
    public void markSent(Instant now) {
        this.sentAt = now;
    }

    public boolean isSent() {
        return sentAt != null;
    }
}
