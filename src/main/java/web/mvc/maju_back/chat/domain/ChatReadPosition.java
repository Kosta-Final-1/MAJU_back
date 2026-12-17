package web.mvc.maju_back.chat.domain;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "last_message_seq")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatReadPosition {
        @EmbeddedId
        private ChatReadPositionId id;

        public ChatReadPosition(Long chatRoomId, Long lastMessageId) {
            this.id = new ChatReadPositionId(chatRoomId, lastMessageId);
        }
    }


