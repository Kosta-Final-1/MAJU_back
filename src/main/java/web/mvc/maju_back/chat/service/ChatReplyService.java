package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import web.mvc.maju_back.chat.ai.ChatReplyGenerator;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatReplyJob;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;

import java.util.Optional;

/**
 * 잠금 밖에서 답장을 만들고, 짧은 트랜잭션으로 대기 중인 답변 행에 채웁니다.
 * A-06 전송과 A-08 재처리가 함께 씁니다. 호출하는 쪽은 트랜잭션 밖이어야 합니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatReplyService {

    private final ChatReplyGenerator chatReplyGenerator;
    private final ChatMessageRepository chatMessageRepository;
    private final EntityManager entityManager;
    private final TransactionTemplate transactionTemplate;

    /**
     * 답장을 만들어 답변 행에 채운 결과를 돌려줍니다.
     * 만들기에 실패했거나 그사이 답변 행이 지워졌으면 빈 값을 돌려주며, 행은 실패 상태로 남습니다.
     */
    public Optional<ChatLastMessageResponse> reply(ChatReplyJob job) {
        String replyText;
        try {
            replyText = chatReplyGenerator.generate(job);
        } catch (RuntimeException e) {
            log.warn("페르소나 답장 생성 실패 roomId={}, replyMessageId={}", job.roomId(), job.replyMessageId(), e);
            return Optional.empty();
        }
        Optional<ChatLastMessageResponse> saved = transactionTemplate.execute(status -> fill(job, replyText));
        if (saved != null && saved.isPresent()) {
            log.info("페르소나 답장 저장 완료 roomId={} replyMessageId={}", job.roomId(), job.replyMessageId());
        }
        return saved;
    }

    // 방 행을 잠그고, 아직 실패 상태인 답변 행에만 내용을 채운다. 이미 성공했으면 그 상태를 그대로 돌려준다.
    private Optional<ChatLastMessageResponse> fill(ChatReplyJob job, String replyText) {
        entityManager.find(ChatRoom.class, job.roomId(), LockModeType.PESSIMISTIC_WRITE);

        Optional<ChatMessage> found = chatMessageRepository.findByIdAndChatRoomId(job.replyMessageId(), job.roomId());
        if (found.isEmpty()) {
            log.info("답장 생성 중 답변 행이 사라짐 roomId={}, replyMessageId={}", job.roomId(), job.replyMessageId());
            return Optional.empty();
        }
        ChatMessage reply = found.get();
        if (!reply.isStatus()) {
            reply.completeReply(replyText);
        }
        return Optional.of(ChatLastMessageResponse.from(reply));
    }
}
