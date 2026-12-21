package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatMessageText;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatMessageRetryResponse;
import web.mvc.maju_back.chat.dto.ChatReplyJob;
import web.mvc.maju_back.chat.dto.ChatReplyPersona;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatReplyFailedException;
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
    private final ChatReplyService chatReplyService;
    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;

    /**
     * A-08 실패한 AI 답변 재처리. 같은 행을 다시 채웁니다.
     * 확인은 트랜잭션 안에서, 답장 만들기는 잠금 밖에서 합니다. 만들기에 실패하면 503입니다.
     */
    public ChatMessageRetryResponse retry(Long memberId, Long roomId, Long messageId) {
        ChatReplyJob job = transactionTemplate.execute(status -> prepareRetry(memberId, roomId, messageId));
        ChatLastMessageResponse reply = chatReplyService.reply(job).orElseThrow(ChatReplyFailedException::new);
        return new ChatMessageRetryResponse(reply);
    }

    // 방을 잠그고 재처리할 수 있는 답변인지 확인한 뒤 잠금 밖에서 쓸 값을 담는다. transactionTemplate 안에서만 부른다.
    private ChatReplyJob prepareRetry(Long memberId, Long roomId, Long messageId) {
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

        // 8) 잠금 밖에서 쓸 값만 담습니다.
        return new ChatReplyJob(memberId, roomId, question.getId(), message.getId(),
                ChatMessageText.forQuestion(question), ChatReplyPersona.from(room.getPersona().getPersonaInfo()));
    }
}