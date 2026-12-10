package web.mvc.maju_back.chat.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.chat.domain.ChatRoom;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {
}