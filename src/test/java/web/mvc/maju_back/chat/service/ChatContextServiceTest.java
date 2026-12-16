package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatContextRequest;
import web.mvc.maju_back.chat.dto.ChatContextResponse;
import web.mvc.maju_back.chat.dto.ChatContextSnapshot;
import web.mvc.maju_back.chat.dto.RetrievalStatus;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;

/** ChatContextService가 Reader 결과로 응답을 만들고 트랜잭션을 걸지 않는지 확인하는 테스트 */
class ChatContextServiceTest {

    private final ChatContextReader chatContextReader = mock(ChatContextReader.class);
    private final ChatContextService chatContextService = new ChatContextService(chatContextReader);

    /** 문자열 ID를 숫자로 바꿔 Reader에 넘기고, 검색 미연결 상태의 응답을 만든다. */
    @Test
    void buildsUnavailableResponseFromSnapshot() {
        List<ChatContextMessage> recentMessages = List.of(new ChatContextMessage("98", "USER", "안녕"));
        when(chatContextReader.read(10L, 1L, 100L))
                .thenReturn(new ChatContextSnapshot("10", "20", recentMessages));

        ChatContextResponse response = chatContextService.buildContext(
                10L, new ChatContextRequest("1", "100", "질문", null));

        assertEquals("10", response.chatRoomId());
        assertEquals("20", response.personaId());
        assertEquals(RetrievalStatus.UNAVAILABLE, response.retrievalStatus());
        assertEquals(recentMessages, response.recentMessages());
        assertEquals(List.of(), response.relatedChunks());
        assertEquals("", response.contextText());
        assertFalse(response.truncated());
    }

    /** Reader의 404 예외를 바꾸지 않고 그대로 전달한다. */
    @Test
    void propagatesReaderException() {
        when(chatContextReader.read(10L, 1L, 100L)).thenThrow(new ChatRoomNotFoundException());

        assertThrows(ChatRoomNotFoundException.class, () -> chatContextService.buildContext(
                10L, new ChatContextRequest("1", "100", "질문", null)));
    }

    /** 외부 호출이 들어올 자리라 buildContext와 클래스에 트랜잭션이 없어야 한다. */
    @Test
    void buildContextHasNoTransaction() throws NoSuchMethodException {
        assertNull(ChatContextService.class.getAnnotation(Transactional.class));
        assertNull(ChatContextService.class
                .getMethod("buildContext", Long.class, ChatContextRequest.class)
                .getAnnotation(Transactional.class));
    }
}
