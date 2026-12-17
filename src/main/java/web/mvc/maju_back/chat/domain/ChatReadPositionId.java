package web.mvc.maju_back.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Embeddable
@Getter
@EqualsAndHashCode
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatReadPositionId implements Serializable {

    @Column(name = "chat_room_id", nullable = false)
    private Long chatRoomId;

    @Column(name = "last_messages_id", nullable = false)
    private Long lastMessageId;

    public ChatReadPositionId(Long chatRoomId, Long lastMessageId) {
        this.chatRoomId = chatRoomId;
        this.lastMessageId = lastMessageId;
    }
}