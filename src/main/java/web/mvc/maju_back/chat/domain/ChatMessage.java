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
import web.mvc.maju_back.image.domain.Image;

import java.time.Instant;

@Entity
@Table(name = "chat_messages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chat_room_id", nullable = false)
    private ChatRoom chatRoom;

    @Column(name = "sender_type", nullable = false)
    private String senderType;

    @Column(name = "message_type", nullable = false)
    private String messageType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "image_id")
    private Image image;

    @Column(name = "content", columnDefinition = "TEXT")
    private String content;

    @Column(name = "is_current", nullable = false)
    private boolean current;

    @Column(name = "client_request_id", nullable = false, length = 36)
    private String clientRequestId;

    @Column(name = "status", nullable = false)
    private boolean status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Builder
    public ChatMessage(
            ChatRoom chatRoom,
            String senderType,
            String messageType,
            Image image,
            String content,
            String clientRequestId
    ) {
        this.chatRoom = chatRoom;
        this.senderType = senderType;
        this.messageType = messageType;
        this.image = image;
        this.content = content;
        this.clientRequestId = clientRequestId;
        this.current = false;
        this.status = false;
        this.createdAt = Instant.now();
    }
    /** 전송이 끝나면 성공 상태(true)로 바꿉니다. */
    public void markSent() {
        this.status = true;
    }

    /** 선택한 후보를 쓰면 true, 원본으로 되돌리면 false입니다. 원본 내용은 바꾸지 않습니다. */
    public void changeFeedbackApplied(boolean feedbackApplied) {
        this.current = feedbackApplied;
    }

    /** 답장 생성(처음 전송·재처리)에 성공하면 답변 내용을 채우고 성공 상태(true)로 바꿉니다. */
    public void completeReply(String newContent) {
        this.content = newContent;
        this.status = true;
    }
}