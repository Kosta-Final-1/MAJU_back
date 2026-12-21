package web.mvc.maju_back.chat.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.chat.domain.ChatFeedbackCandidate;

import java.util.Optional;

public interface ChatFeedbackCandidateRepository extends JpaRepository<ChatFeedbackCandidate, Long> {

    /** 그 원본에서 만든 후보일 때만 찾습니다. */
    Optional<ChatFeedbackCandidate> findByIdAndOriginalMessageId(Long id, Long originalMessageId);
}
