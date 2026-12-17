package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;

/** ChatSelectedContentResolver가 선택된 후보 내용만 바꾸고 원본 번호·발신자를 유지하는지 확인하는 테스트 */
class ChatSelectedContentResolverTest {

    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatSelectedContentResolver resolver = new ChatSelectedContentResolver(chatMessageRepository);

    /** is_current인 메시지가 없으면 후보를 조회하지 않고 원본 그대로 바꾼다. */
    @Test
    void keepsOriginalWithoutSelection() {
        List<ChatMessage> messages = List.of(message(1L, "USER", "질문", false), message(2L, "PERSONA", "원래 답", false));

        List<ChatContextMessage> result = resolver.resolve(messages);

        assertEquals(List.of(new ChatContextMessage("1", "USER", "질문"),
                new ChatContextMessage("2", "PERSONA", "원래 답")), result);
        verify(chatMessageRepository, never()).findSelectedContents(any());
    }

    /** 선택된 후보가 있으면 content만 바꾸고 messageId·senderType·순서는 유지한다. */
    @Test
    void replacesContentWithSelectedCandidate() {
        List<ChatMessage> messages = List.of(message(1L, "USER", "질문", false), message(2L, "PERSONA", "원래 답", true));
        List<ChatSelectedContentRow> rows = List.of(row(2L, "고친 답"));
        when(chatMessageRepository.findSelectedContents(List.of(2L))).thenReturn(rows);

        List<ChatContextMessage> result = resolver.resolve(messages);

        assertEquals(List.of(new ChatContextMessage("1", "USER", "질문"),
                new ChatContextMessage("2", "PERSONA", "고친 답")), result);
    }

    /** is_current인데 선택 행이 없으면 원본 내용을 쓴다. */
    @Test
    void keepsOriginalWhenSelectionRowMissing() {
        List<ChatMessage> messages = List.of(message(2L, "PERSONA", "원래 답", true));
        when(chatMessageRepository.findSelectedContents(List.of(2L))).thenReturn(List.of());

        assertEquals("원래 답", resolver.resolve(messages).getFirst().content());
    }

    // 테스트용 메시지를 만든다.
    private ChatMessage message(Long id, String senderType, String content, boolean current) {
        ChatMessage message = mock(ChatMessage.class);
        when(message.getId()).thenReturn(id);
        when(message.getSenderType()).thenReturn(senderType);
        when(message.getContent()).thenReturn(content);
        when(message.isCurrent()).thenReturn(current);
        return message;
    }

    // 선택된 후보 조회 결과 한 줄을 만든다.
    private ChatSelectedContentRow row(Long messageId, String content) {
        ChatSelectedContentRow row = mock(ChatSelectedContentRow.class);
        when(row.getMessageId()).thenReturn(messageId);
        when(row.getContent()).thenReturn(content);
        return row;
    }
}
