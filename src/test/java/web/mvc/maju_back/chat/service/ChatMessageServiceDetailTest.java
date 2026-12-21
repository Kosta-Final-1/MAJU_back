package web.mvc.maju_back.chat.service;

import web.mvc.maju_back.image.repository.ImageRepository;
import jakarta.persistence.EntityManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatMessageDetailResponse;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class ChatMessageServiceDetailTest {

    private final ChatRoomRepository chatRoomRepository = mock(ChatRoomRepository.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final ChatReplyService chatReplyService = mock(ChatReplyService.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);
    private final ChatReadPositionRepository chatReadPositionRepository = mock(ChatReadPositionRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final ChatMessageService service = new ChatMessageService(
            chatRoomRepository, chatMessageRepository, chatReplyService, chatReadPositionRepository, entityManager,
            new ChatSelectedContentResolver(chatMessageRepository), transactionTemplate, mock(ImageRepository.class));

    /** 테스트용 메시지를 만듭니다. 보낸 사람(senderType)을 바꿔 가며 쓰려고 매개변수로 받습니다. */
    private ChatMessage message(long id, String senderType) {
        ChatRoom room = ChatRoom.builder().build();
        ReflectionTestUtils.setField(room, "id", 1L);
        ChatMessage message = ChatMessage.builder()
                .chatRoom(room)
                .senderType(senderType)
                .messageType("TEXT")
                .content("안녕")
                .clientRequestId("req-" + id)
                .build();
        ReflectionTestUtils.setField(message, "id", id);
        message.markSent();
        return message;
    }

    private void givenMyRoom() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.of(mock(ChatRoom.class)));
    }

    @Test
    void personaMessageIsReturnedWithEmptyCandidates() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.of(message(10L, "PERSONA")));

        ChatMessageDetailResponse response = service.getMessage(7L, 1L, 10L);

        assertEquals("10", response.messageId());
        assertEquals("1", response.chatRoomId());
        assertEquals(0, response.candidates().size());
    }

    @Test
    void roomNotOwnedIsNotFound() {
        when(chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(1L, 7L))
                .thenReturn(Optional.empty());

        assertThrows(ChatRoomNotFoundException.class, () -> service.getMessage(7L, 1L, 10L));
        verifyNoInteractions(chatMessageRepository);
    }

    @Test
    void missingOrOtherRoomMessageIsNotFound() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L)).thenReturn(Optional.empty());

        assertThrows(ChatMessageNotFoundException.class, () -> service.getMessage(7L, 1L, 10L));
    }

    @Test
    void userMessageIsRejectedAsNotAiMessage() {
        givenMyRoom();
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L))
                .thenReturn(Optional.of(message(10L, "USER")));

        assertThrows(NotAiMessageException.class, () -> service.getMessage(7L, 1L, 10L));
    }

    @Test
    void selectedCandidateIsReflected() {
        givenMyRoom();
        ChatMessage reply = message(10L, "PERSONA");
        reply.changeFeedbackApplied(true);
        ChatSelectedContentRow row = mock(ChatSelectedContentRow.class);
        when(row.getMessageId()).thenReturn(10L);
        when(row.getCandidateId()).thenReturn(501L);
        when(row.getContent()).thenReturn("고친 답");
        when(chatMessageRepository.findByIdAndChatRoomId(10L, 1L)).thenReturn(Optional.of(reply));
        when(chatMessageRepository.findSelectedContents(List.of(10L))).thenReturn(List.of(row));

        ChatMessageDetailResponse response = service.getMessage(7L, 1L, 10L);

        assertEquals("고친 답", response.content());
        assertEquals("501", response.selectedCandidateId());
        assertEquals("안녕", reply.getContent());
    }
}
