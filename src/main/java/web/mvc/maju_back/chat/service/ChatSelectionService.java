package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.chat.domain.ChatFeedbackCandidate;
import web.mvc.maju_back.chat.domain.ChatFeedbackSelection;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatSelectionResponse;
import web.mvc.maju_back.chat.exception.CandidateMismatchException;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomInactiveException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.repository.ChatFeedbackCandidateRepository;
import web.mvc.maju_back.chat.repository.ChatFeedbackSelectionRepository;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.PersonaStatus;

import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ChatSelectionService {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatFeedbackCandidateRepository chatFeedbackCandidateRepository;
    private final ChatFeedbackSelectionRepository chatFeedbackSelectionRepository;
    private final ChatEmbbedInvalidator chatEmbbedInvalidator;
    private final EntityManager entityManager;

    /**
     * A-14 답변에 보여 줄 후보를 고릅니다. candidateId가 null이면 원본으로 되돌립니다.
     * 마지막 답변이 아니어도 되며, 이미 이어진 대화는 다시 만들지 않습니다.
     */
    @Transactional
    public ChatSelectionResponse select(
            Long memberId, Long roomId, Long messageId, Long candidateId, String selectionReason) {
        ChatRoom room = chatRoomRepository
                .findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId)
                .orElseThrow(ChatRoomNotFoundException::new);
        // 같은 방의 선택과 후보 저장은 방 잠금으로 한 번에 하나씩 처리한다.
        entityManager.find(ChatRoom.class, roomId, LockModeType.PESSIMISTIC_WRITE);

        ChatMessage reply = findReply(room, messageId);
        ChatFeedbackCandidate selected = candidateId == null ? null : chatFeedbackCandidateRepository
                .findByIdAndOriginalMessageId(candidateId, messageId)
                .orElseThrow(() -> new CandidateMismatchException("이 답변의 후보가 아닙니다."));

        saveSelection(messageId, selected, selectionReason);
        reply.changeFeedbackApplied(selected != null);
        room.recordActivity(Instant.now());
        ChatSelectionResponse response = ChatSelectionResponse.of(reply, selected);

        // 검색에도 바뀐 내용이 쓰이게 묶음을 지운다. 이 호출은 영속성 컨텍스트를 비우므로 마지막에 둔다.
        chatEmbbedInvalidator.invalidate(roomId, messageId);
        return response;
    }

    private ChatMessage findReply(ChatRoom room, Long messageId) {
        if (!"ACTIVE".equals(room.getStatus()) || room.getPersona().getStatus() != PersonaStatus.ACTIVE) {
            throw new ChatRoomInactiveException("사용할 수 없는 채팅방입니다.");
        }

        ChatMessage message = chatMessageRepository.findByIdAndChatRoomId(messageId, room.getId())
                .orElseThrow(ChatMessageNotFoundException::new);

        if (!"PERSONA".equals(message.getSenderType())) {
            throw new NotAiMessageException("페르소나 답변 메시지가 아닙니다.");
        }
        return message;
    }

    private void saveSelection(Long messageId, ChatFeedbackCandidate selected, String selectionReason) {
        Optional<ChatFeedbackSelection> current = chatFeedbackSelectionRepository.findByOriginalMessageId(messageId);
        if (selected == null) {
            current.ifPresent(chatFeedbackSelectionRepository::delete);
        } else if (current.isPresent()) {
            current.get().change(selected, selectionReason);
        } else {
            chatFeedbackSelectionRepository.save(ChatFeedbackSelection.builder()
                    .candidate(selected)
                    .comment(selectionReason)
                    .build());
        }
    }
}
