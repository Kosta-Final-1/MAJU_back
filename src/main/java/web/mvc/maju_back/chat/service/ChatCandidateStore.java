package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.chat.domain.ChatFeedbackCandidate;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatCandidateDraft;
import web.mvc.maju_back.chat.dto.ChatCandidateResponse;
import web.mvc.maju_back.chat.dto.ChatCandidateTarget;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomInactiveException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.exception.NotLastAiMessageException;
import web.mvc.maju_back.chat.repository.ChatFeedbackCandidateRepository;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.persona.domain.PersonaStatus;

import java.util.List;

/**
 * 후보 생성 앞뒤의 DB 작업을 담당합니다.
 * AI 응답을 기다리는 동안 DB 연결과 방 잠금을 잡지 않도록 읽기와 저장을 각각 짧은 트랜잭션으로 나눕니다.
 */
@Component
@RequiredArgsConstructor
public class ChatCandidateStore {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatFeedbackCandidateRepository chatFeedbackCandidateRepository;
    private final ChatSelectedContentResolver chatSelectedContentResolver;
    private final EntityManager entityManager;

    /** 후보를 만들 수 있는 답변인지 확인하고 AI에 넘길 값을 읽습니다. */
    @Transactional(readOnly = true)
    public ChatCandidateTarget readTarget(Long memberId, Long roomId, Long messageId) {
        ChatRoom room = findMyRoom(memberId, roomId);
        ChatMessage reply = findLastReply(room, messageId);

        // 답변 바로 앞의 사용자 메시지가 다시 답해야 할 질문입니다.
        ChatMessage question = chatMessageRepository
                .findFirstByChatRoomIdAndIdLessThanAndSenderTypeOrderByIdDesc(roomId, messageId, "USER")
                .orElseThrow(ChatMessageNotFoundException::new);

        String currentReply = chatSelectedContentResolver.resolve(List.of(reply)).getFirst().content();
        return ChatCandidateTarget.of(question, currentReply, room.getPersona().getPersonaInfo());
    }

    /**
     * 후보를 저장합니다. AI를 기다리는 동안 새 메시지가 왔을 수 있어 방을 잠그고 다시 확인합니다.
     * 원본 메시지와 현재 선택은 바꾸지 않습니다.
     */
    @Transactional
    public List<ChatCandidateResponse> save(
            Long memberId, Long roomId, Long messageId, List<ChatCandidateDraft> drafts) {
        ChatRoom room = findMyRoom(memberId, roomId);
        entityManager.find(ChatRoom.class, roomId, LockModeType.PESSIMISTIC_WRITE);
        ChatMessage reply = findLastReply(room, messageId);

        List<ChatFeedbackCandidate> candidates = drafts.stream()
                .map(draft -> ChatFeedbackCandidate.builder()
                        .originalMessage(reply)
                        .content(draft.content())
                        .reason(draft.reason())
                        .build())
                .toList();
        return chatFeedbackCandidateRepository.saveAll(candidates).stream()
                .map(ChatCandidateResponse::from)
                .toList();
    }

    private ChatRoom findMyRoom(Long memberId, Long roomId) {
        return chatRoomRepository
                .findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId)
                .orElseThrow(ChatRoomNotFoundException::new);
    }

    // 활성 방의 마지막 메시지이면서 완료된 페르소나 답변만 통과시킨다.
    private ChatMessage findLastReply(ChatRoom room, Long messageId) {
        if (!"ACTIVE".equals(room.getStatus()) || room.getPersona().getStatus() != PersonaStatus.ACTIVE) {
            throw new ChatRoomInactiveException("사용할 수 없는 채팅방입니다.");
        }

        ChatMessage message = chatMessageRepository.findByIdAndChatRoomId(messageId, room.getId())
                .orElseThrow(ChatMessageNotFoundException::new);

        if (!"PERSONA".equals(message.getSenderType())) {
            throw new NotAiMessageException("페르소나 답변 메시지가 아닙니다.");
        }
        if (!message.isStatus() || chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(room.getId(), messageId)) {
            throw new NotLastAiMessageException("마지막 완료 답변이 아닙니다.");
        }
        return message;
    }
}
