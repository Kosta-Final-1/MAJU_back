package web.mvc.maju_back.chat.service;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.dto.ChatChunkMessage;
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
    // 저장된 묶음이 없을 때의 시작 기준입니다. 메시지 번호는 1부터라 모든 메시지가 대상이 됩니다.
    private static final long NO_CHUNK_YET = 0L;
    // 시작값입니다. 한 번에 만들 최대 묶음 수(설계 기본 maxChunks 10)입니다.
    public static final int MAX_CHUNKS_PER_RUN = 10;
    // 한 번에 읽을 최대 메시지 수입니다. 턴을 자르지 않아 묶음이 20개를 조금 넘을 수 있으므로 끝부분은 다음 실행으로 넘어갑니다.
    private static final int PENDING_MESSAGE_LIMIT = ChatChunkBuilder.CHUNK_MESSAGE_SIZE * MAX_CHUNKS_PER_RUN;

    private final ChatEmbbedRepository chatEmbbedRepository;
    private final ChatMessageRepository chatMessageRepository;

    /**
     * 이미 저장된 마지막 묶음 다음부터 아직 묶지 않은 메시지를 오래된 순서로 읽습니다.
     * 중간에 빠진 구간(메시지 수정·삭제로 생긴 빈틈)은 아직 찾지 않습니다. 변경·삭제 연동 때 추가합니다.
     */
    @Transactional(readOnly = true)
    public ChatChunkSource readPendingMessages(Long roomId) {
        Long afterMessageId = chatEmbbedRepository.findLastEndMessageId(roomId).orElse(NO_CHUNK_YET);
        List<ChatChunkMessage> messages = chatMessageRepository
                .findChunkCandidates(roomId, afterMessageId, CHUNK_SENDER_TYPES,
                        PageRequest.of(0, PENDING_MESSAGE_LIMIT))
                .stream()
                .map(ChatChunkMessage::from)
                .toList();
        return new ChatChunkSource(roomId, afterMessageId, messages);
    }
}
