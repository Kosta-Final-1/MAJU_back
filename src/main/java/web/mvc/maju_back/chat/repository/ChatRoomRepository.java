package web.mvc.maju_back.chat.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.chat.domain.ChatRoom;

import java.util.Optional;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {
    Optional<ChatRoom> findByPersonaId(Long personaId); // 페르소나 번호로 채팅방 찾기 (없으면 빈 값)
}