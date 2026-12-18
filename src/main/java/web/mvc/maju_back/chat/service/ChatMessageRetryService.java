package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatMessageRetryResponse;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.MessageNotRetryableException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;

@Service
@RequiredArgsConstructor
public class ChatMessageRetryService {

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatReplyGenerator chatReplyGenerator;
    private final EntityManager entityManager;

    /**
     * A-08 실패한 AI 답변 재처리. 같은 행을 다시 채웁니다.
     */
    @Transactional
    public ChatMessageRetryResponse retry(Long memberId, Long roomId, Long messageId) {
        // 1) 내 방인지 확인합니다. 없으면 404
        ChatRoom room = chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId)
                .orElseThrow(ChatRoomNotFoundException::new);

        // 2) 재처리와 새 메시지가 겹치지 않게 방 행을 잠급니다.
        entityManager.find(ChatRoom.class, roomId, LockModeType.PESSIMISTIC_WRITE);

        // 3) 그 방의 메시지를 찾습니다. 없거나 다른 방이면 404
        ChatMessage message = chatMessageRepository.findByIdAndChatRoomId(messageId, roomId)
                .orElseThrow(ChatMessageNotFoundException::new);

        // 4) 페르소나 답변이 아니면 409
        if (!"PERSONA".equals(message.getSenderType())) {
            throw new NotAiMessageException("페르소나 답변 메시지가 아닙니다.");
        }

        // 5) 이미 성공한 답변이면 다시 처리할 수 없습니다. 409
        if (message.isStatus()) {
            throw new MessageNotRetryableException("실패한 답변만 다시 처리할 수 있습니다.");
        }

        // 6) 뒤에 이어진 메시지가 있으면 안 됩니다. 409 (A-09와 같은 저장소 메서드)
        if (chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(roomId, messageId)) {
            throw new MessageNotRetryableException("뒤에 이어진 메시지가 있어 다시 처리할 수 없습니다.");
        }

        // 7) 이 답변 바로 앞의 사용자 메시지를 찾습니다. 없으면 409
        ChatMessage question = chatMessageRepository
                .findFirstByChatRoomIdAndIdLessThanAndSenderTypeOrderByIdDesc(roomId, messageId, "USER")
                .orElseThrow(() -> new MessageNotRetryableException("질문 메시지를 찾을 수 없습니다."));

        // 8) 답변을 다시 만들고 같은 행에 채웁니다.
        String replyText = chatReplyGenerator.generate(room, question.getContent());
        message.completeRetry(replyText);

        return new ChatMessageRetryResponse(ChatLastMessageResponse.from(message));
    }
}