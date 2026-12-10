package web.mvc.maju_back.chat.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.chat.domain.ChatMessage;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
}