package web.mvc.maju_back.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import web.mvc.maju_back.common.domain.BaseTimeEntity;

/** 원본 답변에 현재 선택된 후보입니다. 원본마다 한 행만 있고, 원본으로 되돌리면 행을 지웁니다. */
@Entity
@Table(name = "select_feedback")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatFeedbackSelection extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "feedback_message_id", nullable = false)
    private ChatFeedbackCandidate candidate;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false, unique = true)
    private ChatMessage originalMessage;

    @Column(name = "comment", nullable = false, columnDefinition = "TEXT")
    private String comment;

    @Builder
    public ChatFeedbackSelection(ChatFeedbackCandidate candidate, String comment) {
        this.candidate = candidate;
        this.originalMessage = candidate.getOriginalMessage();
        this.comment = comment;
    }

    /** 같은 원본의 다른 후보를 고르면 행을 새로 만들지 않고 내용을 바꿉니다. */
    public void change(ChatFeedbackCandidate candidate, String comment) {
        this.candidate = candidate;
        this.comment = comment;
    }
}
