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

    // 사유 키는 "종류:가운데 값:시간대" 세 조각이다.
    private static final int KEY_PART_COUNT = 3;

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
     * 운영 DB에 이미 이 모양으로 저장돼 있어서 모양을 바꾸지 않는다.
     */
    public static String memoryKey(Long memoryInfoId, String slotName) {
        return OccasionType.MEMORY.key(String.valueOf(memoryInfoId), slotName);
    }

    /** 날짜 없는 기억으로 보내는 알림의 사유 키 예: UNDATED:7:EVENING */
    public static String undatedKey(Long memoryInfoId, String slotName) {
        return OccasionType.UNDATED.key(String.valueOf(memoryInfoId), slotName);
    }

    /**
     * 공휴일로 보내는 알림의 사유 키 예: HOLIDAY:CHRISTMAS:AFTERNOON
     * 공휴일 목록(service.Holiday)은 서비스 쪽 규칙이라, 도메인이 그 enum에 기대지 않게 이름만 받는다.
     */
    public static String holidayKey(String holidayName, String slotName) {
        return OccasionType.HOLIDAY.key(holidayName, slotName);
    }

    /** 사유 키의 종류다. 모르는 키면 null이다. 재시도 전에 종류에 맞게 다시 확인하는 데 쓴다. */
    public OccasionType occasionType() {
        return OccasionType.fromKey(occasionKey);
    }

    /** 사유 키의 가운데 값이다. 기억이면 기억 id, 공휴일이면 공휴일 이름이다. 예: "12", "CHRISTMAS" */
    public String occasionId() {
        String[] parts = occasionKey.split(OccasionType.SEPARATOR);
        return parts.length == KEY_PART_COUNT ? parts[1] : null;
    }

    /**
     * 날짜 있는 기억으로 보낸 알림이면 사유 키에서 기억 id를 꺼낸다. 다른 종류(예: 공휴일)면 null이다.
     * 재시도 전에 그 기억이 아직 보낼 대상인지 확인하는 데 쓴다.
     */
    public Long memoryInfoId() {
        return occasionType() == OccasionType.MEMORY ? Long.valueOf(occasionId()) : null;
    }

    /** 날짜 없는 기억으로 보낸 알림이면 기억 id, 다른 종류면 null이다. */
    public Long undatedMemoryInfoId() {
        return occasionType() == OccasionType.UNDATED ? Long.valueOf(occasionId()) : null;
    }

    /** FCM 발송에 성공했을 때 부른다. */
    public void markSent(Instant now) {
        this.sentAt = now;
    }

    public boolean isSent() {
        return sentAt != null;
    }
}
