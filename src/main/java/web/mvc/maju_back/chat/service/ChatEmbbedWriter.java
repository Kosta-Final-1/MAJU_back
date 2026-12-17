package web.mvc.maju_back.chat.service;

import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatEmbbed;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatChunk;
import web.mvc.maju_back.chat.dto.ChatChunkMessage;
import web.mvc.maju_back.chat.dto.ChatChunkSource;
import web.mvc.maju_back.chat.dto.ChatEmbbedBatchResult;
import web.mvc.maju_back.chat.dto.ChatEmbbedSaveStatus;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;

/**
 * M-02: 임베딩이 끝난 묶음을 방 잠금 아래에서 다시 확인하고 저장합니다.
 * 임베딩 서버 호출이 끝난 뒤에만 짧은 쓰기 트랜잭션을 엽니다.
 */
@Service
@RequiredArgsConstructor
public class ChatEmbbedWriter {

    private static final String ACTIVE_ROOM_STATUS = "ACTIVE";

    private final EntityManager entityManager;
    private final ChatEmbbedRepository chatEmbbedRepository;
    private final ChatMessageRepository chatMessageRepository;

    /**
     * 방 행을 잠근 뒤 방 상태, 다른 실행의 선저장 여부, 원문 변경 여부를 확인하고 묶음 벡터를 저장합니다.
     * chunks와 embeddings는 같은 순서·같은 개수여야 합니다.
     */
    @Transactional
    public ChatEmbbedBatchResult save(ChatChunkSource source, List<ChatChunk> chunks, List<float[]> embeddings) {
        if (chunks.isEmpty() || chunks.size() != embeddings.size()) {
            throw new IllegalArgumentException("묶음과 벡터는 1개 이상, 같은 개수여야 합니다.");
        }
        Long roomId = source.chatRoomId();

        // 같은 방의 저장을 한 번에 하나씩만 하도록 방 행을 잠근다. 다른 실행은 이 트랜잭션이 끝날 때까지 기다린다.
        ChatRoom chatRoom = entityManager.find(ChatRoom.class, roomId, LockModeType.PESSIMISTIC_WRITE);
        if (!isAvailable(chatRoom)) {
            return ChatEmbbedBatchResult.skipped(roomId, ChatEmbbedSaveStatus.ROOM_UNAVAILABLE);
        }
        if (!isStillNext(source)) {
            return ChatEmbbedBatchResult.skipped(roomId, ChatEmbbedSaveStatus.ALREADY_SAVED);
        }
        if (!isSourceUnchanged(source, chunks)) {
            return ChatEmbbedBatchResult.skipped(roomId, ChatEmbbedSaveStatus.SOURCE_CHANGED);
        }

        for (int i = 0; i < chunks.size(); i++) {
            chatEmbbedRepository.save(ChatEmbbed.builder()
                    .chatRoom(chatRoom)
                    .embedding(embeddings.get(i))
                    .startMessageId(chunks.get(i).startMessageId())
                    .endMessageId(chunks.get(i).endMessageId())
                    .build());
        }
        return new ChatEmbbedBatchResult(roomId, ChatEmbbedSaveStatus.SAVED, chunks.size());
    }

    // 방이 있고 삭제되지 않은 활성 방인지 확인한다.
    private boolean isAvailable(ChatRoom chatRoom) {
        return chatRoom != null
                && chatRoom.getDeletedAt() == null
                && ACTIVE_ROOM_STATUS.equals(chatRoom.getStatus());
    }

    // 읽은 뒤로 다른 실행이 묶음을 저장하지 않아, 저장된 마지막 번호가 그대로인지 확인한다.
    private boolean isStillNext(ChatChunkSource source) {
        Long lastEnd = chatEmbbedRepository.findLastEndMessageId(source.chatRoomId()).orElse(0L);
        return lastEnd.equals(source.afterMessageId());
    }

    // 묶음에 들어간 메시지를 다시 읽어, 처음 읽었을 때와 번호·발신자·내용이 모두 같은지 확인한다.
    private boolean isSourceUnchanged(ChatChunkSource source, List<ChatChunk> chunks) {
        int coveredCount = chunks.stream().mapToInt(ChatChunk::messageCount).sum();
        List<ChatChunkMessage> current = chatMessageRepository
                .findChunkCandidates(source.chatRoomId(), source.afterMessageId(),
                        ChatChunkReader.CHUNK_SENDER_TYPES, PageRequest.of(0, coveredCount))
                .stream()
                .map(ChatChunkMessage::from)
                .toList();
        return current.equals(source.messages().subList(0, coveredCount));
    }
}
