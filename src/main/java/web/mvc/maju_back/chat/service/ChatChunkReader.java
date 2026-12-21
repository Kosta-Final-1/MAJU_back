package web.mvc.maju_back.chat.service;

import java.util.List;
import java.util.Optional;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.dto.ChatChunkSource;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;

/**
 * M-02 묶음 저장의 DB 읽기를 짧은 읽기 전용 트랜잭션 하나로 처리합니다.
 * 임베딩 서버를 호출하는 동안 DB 연결을 붙잡지 않도록 저장 흐름과 클래스를 나눴습니다.
 */
@Service
@RequiredArgsConstructor
public class ChatChunkReader {

    // 묶음에 넣을 발신자. SYSTEM은 제외합니다.
    // 저장 직전 재확인(ChatEmbbedWriter)도 같은 조건으로 읽어야 하므로 공개합니다.
    public static final List<String> CHUNK_SENDER_TYPES = List.of("USER", "PERSONA");
    // 시작값입니다. 한 번에 만들 최대 묶음 수(설계 기본 maxChunks 10)입니다.
    public static final int MAX_CHUNKS_PER_RUN = 10;
    // 열린 끝에서 한 번에 읽을 최대 메시지 수입니다. 턴을 자르지 않아 묶음이 20개를 조금 넘을 수 있으므로 끝부분은 다음 실행으로 넘어갑니다.
    private static final int PENDING_MESSAGE_LIMIT = ChatChunkBuilder.CHUNK_MESSAGE_SIZE * MAX_CHUNKS_PER_RUN;

    private final ChatEmbbedRepository chatEmbbedRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatSelectedContentResolver chatSelectedContentResolver;

    /**
     * 아직 묶음에 들어가지 않은 가장 앞 메시지부터 읽습니다. 선택된 피드백 후보가 있으면 내용을 후보로 바꿉니다.
     * 뒤에 저장된 묶음이 있으면(지워진 중간 묶음 자리) 그 묶음 직전까지만 읽고 closedRange=true로 표시합니다.
     * 없으면 마지막 묶음 뒤 열린 끝을 최대 200개 읽습니다.
     */
    @Transactional(readOnly = true)
    public ChatChunkSource readPendingMessages(Long roomId) {
        Optional<Long> gapStart = chatEmbbedRepository.findFirstUncoveredMessageId(roomId, CHUNK_SENDER_TYPES);
        if (gapStart.isEmpty()) {
            return new ChatChunkSource(roomId, List.of(), false);
        }

        Optional<Long> nextChunkStart = chatEmbbedRepository.findNextChunkStart(roomId, gapStart.get());
        List<ChatMessage> messages = nextChunkStart.isPresent()
                ? chatMessageRepository.findMessagesInRange(
                        roomId, gapStart.get(), nextChunkStart.get() - 1, CHUNK_SENDER_TYPES)
                : chatMessageRepository.findChunkCandidates(
                        roomId, gapStart.get() - 1, CHUNK_SENDER_TYPES, PageRequest.of(0, PENDING_MESSAGE_LIMIT));
        return new ChatChunkSource(
                roomId, chatSelectedContentResolver.resolveForChunks(messages), nextChunkStart.isPresent());
    }
}
