package web.mvc.maju_back.chat.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.chat.domain.ChatFeedbackSelection;

import java.util.Optional;

public interface ChatFeedbackSelectionRepository extends JpaRepository<ChatFeedbackSelection, Long> {

    Optional<ChatFeedbackSelection> findByOriginalMessageId(Long originalMessageId);
}
