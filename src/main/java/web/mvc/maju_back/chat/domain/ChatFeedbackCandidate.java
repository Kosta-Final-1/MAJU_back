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

import java.time.Instant;

/** AI 답변 하나를 대신할 수 있는 후보입니다. 원본 메시지는 바꾸지 않습니다. 컬럼 철자는 ERD를 그대로 따릅니다. */
@Entity
@Table(name = "sample_feedback_message")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatFeedbackCandidate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chat_message_id", nullable = false)
    private ChatMessage originalMessage;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "reason", nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Column(name = "create_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Builder
    public ChatFeedbackCandidate(ChatMessage originalMessage, String content, String reason) {
        this.originalMessage = originalMessage;
        this.content = content;
        this.reason = reason;
        this.createdAt = Instant.now();
    }
}
