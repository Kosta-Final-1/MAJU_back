package web.mvc.maju_back.notification.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import web.mvc.maju_back.common.domain.BaseTimeEntity;

/** 푸시 알림을 받을 기기(브라우저) 하나다. FCM 토큰 하나가 한 행이다. */
@Entity
@Table(
        name = "push_devices",
        schema = "public",
        uniqueConstraints = @UniqueConstraint(name = PushDevice.TOKEN_UNIQUE_CONSTRAINT, columnNames = "token"))
@Getter
public class PushDevice extends BaseTimeEntity {

    // 동시 등록 충돌을 서비스에서 이 이름으로 구분한다. SQL의 제약 이름과 같아야 한다.
    public static final String TOKEN_UNIQUE_CONSTRAINT = "uq_push_devices_token";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 회원 정보는 쓰지 않고 발송 대상만 찾으면 돼서 Member 대신 ID만 둔다.
    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String token;

    protected PushDevice() {
    }

    public PushDevice(Long memberId, String token) {
        this.memberId = memberId;
        this.token = token;
    }

    /**
     * 같은 토큰으로 다시 등록되면 주인을 지금 회원으로 맞추고 마지막 등록 시각을 갱신한다.
     * 같은 기기에서 다른 회원이 로그인할 수 있고, 주인이 같아도 등록 시각은 남겨야 오래된 토큰을 정리할 수 있다.
     */
    public void reassignTo(Long memberId, Instant now) {
        this.memberId = memberId;
        // 값이 그대로면 JPA가 수정 시각을 바꾸지 않아서 직접 넣는다.
        markUpdated(now);
    }
}
