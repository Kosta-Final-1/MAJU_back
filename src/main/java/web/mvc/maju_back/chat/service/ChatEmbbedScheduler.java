package web.mvc.maju_back.chat.service;

import java.util.List;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import web.mvc.maju_back.chat.exception.EmbeddingFailedException;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;

/**
 * M-02: 주기적으로 아직 묶지 않은 완료 대화가 20개 이상 쌓인 방을 찾아 묶음 벡터를 저장합니다.
 * 메시지 전송 흐름과 분리되어, 임베딩 서버가 느리거나 멈춰도 채팅 응답에는 영향을 주지 않습니다.
 */
@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class ChatEmbbedScheduler {

    // 시작값입니다. 한 번 실행에서 처리할 최대 방 수입니다. 남은 방은 다음 실행에서 처리합니다.
    static final int ROOMS_PER_RUN = 20;

    private final ChatEmbbedRepository chatEmbbedRepository;
    private final ChatEmbbedService chatEmbbedService;

    /**
     * 지정된 간격으로 대상 방을 처리합니다. 방마다 별도 트랜잭션이라 한 방의 실패가 다른 방을 막지 않습니다.
     * 임베딩 서버 장애처럼 다시 시도할 만한 실패가 나면 이번 실행은 멈추고 다음 실행에서 이어 갑니다.
     */
    @Scheduled(
            fixedDelayString = "${app.chat.embedding-batch.delay:1m}",
            initialDelayString = "${app.chat.embedding-batch.delay:1m}"
    )
    public void embedPendingRooms() {
        List<Long> roomIds;
        try {
            roomIds = chatEmbbedRepository.findRoomIdsWithPendingMessages(
                    ChatChunkReader.CHUNK_SENDER_TYPES, ChatChunkBuilder.CHUNK_MESSAGE_SIZE,
                    PageRequest.of(0, ROOMS_PER_RUN));
        } catch (RuntimeException e) {
            log.warn("대화 묶음 대상 방 조회 실패", e);
            return;
        }

        int success = 0;
        int skipped = 0;
        int failed = 0;
        for (Long roomId : roomIds) {
            try {
                var result = chatEmbbedService.embedPendingChunks(roomId);
                if (result != null && result.savedChunkCount() > 0) {
                    success++;
                } else {
                    skipped++;
                }
            } catch (EmbeddingFailedException e) {
                failed++;
                log.warn("대화 묶음 임베딩 실패 roomId={}, retryable={}", roomId, e.isRetryable());
                if (e.isRetryable()) {
                    break;
                }
            } catch (RuntimeException e) {
                failed++;
                log.warn("대화 묶음 저장 실패 roomId={}", roomId, e);
            }
        }
        (failed > 0 ? log.atWarn() : log.atInfo()).log(
                "임베딩 집계 total={} success={} skipped={} failed={} pending={}",
                roomIds.size(), success, skipped, failed, roomIds.size() - success - skipped - failed);
    }
}
