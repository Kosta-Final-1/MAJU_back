package web.mvc.maju_back.chat.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;

import web.mvc.maju_back.chat.exception.EmbeddingFailedException;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;

/** ChatEmbbedScheduler의 대상 방 조회 조건과 실패 시 계속·중단 규칙을 확인하는 테스트 */
class ChatEmbbedSchedulerTest {

    private final ChatEmbbedRepository repository = mock(ChatEmbbedRepository.class);
    private final ChatEmbbedService service = mock(ChatEmbbedService.class);
    private final ChatEmbbedScheduler scheduler = new ChatEmbbedScheduler(repository, service);

    /** USER·PERSONA 메시지가 20개 이상 쌓인 방을 최대 20개 찾아 차례로 처리한다. */
    @Test
    void processesEachPendingRoom() {
        when(repository.findRoomIdsWithPendingMessages(any(), anyLong(), any())).thenReturn(List.of(1L, 2L));

        scheduler.embedPendingRooms();

        verify(repository).findRoomIdsWithPendingMessages(
                ChatChunkReader.CHUNK_SENDER_TYPES, 20L, PageRequest.of(0, ChatEmbbedScheduler.ROOMS_PER_RUN));
        verify(service).embedPendingChunks(1L);
        verify(service).embedPendingChunks(2L);
    }

    /** 임베딩 서버 장애처럼 다시 시도할 실패면 이번 실행을 멈춘다. */
    @Test
    void stopsOnRetryableEmbeddingFailure() {
        when(repository.findRoomIdsWithPendingMessages(any(), anyLong(), any())).thenReturn(List.of(1L, 2L));
        when(service.embedPendingChunks(1L)).thenThrow(new EmbeddingFailedException("down", true));

        scheduler.embedPendingRooms();

        verify(service, never()).embedPendingChunks(2L);
    }

    /** 다시 시도해도 안 될 실패나 다른 오류는 그 방만 건너뛰고 다음 방을 처리한다. */
    @Test
    void continuesOnOtherFailures() {
        when(repository.findRoomIdsWithPendingMessages(any(), anyLong(), any())).thenReturn(List.of(1L, 2L, 3L));
        when(service.embedPendingChunks(1L)).thenThrow(new EmbeddingFailedException("too long", false));
        when(service.embedPendingChunks(2L)).thenThrow(new IllegalStateException("db"));

        scheduler.embedPendingRooms();

        verify(service).embedPendingChunks(3L);
    }

    /** 대상 방 조회가 실패하면 아무 방도 처리하지 않고 다음 실행을 기다린다. */
    @Test
    void skipsRunWhenRoomQueryFails() {
        when(repository.findRoomIdsWithPendingMessages(any(), anyLong(), any())).thenThrow(new IllegalStateException("db"));

        scheduler.embedPendingRooms();

        verifyNoInteractions(service);
    }
}
