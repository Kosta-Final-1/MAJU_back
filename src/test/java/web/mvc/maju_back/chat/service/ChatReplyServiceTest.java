package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import web.mvc.maju_back.chat.ai.ChatReplyGenerator;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatReplyJob;
import web.mvc.maju_back.chat.dto.ChatReplyPersona;
import web.mvc.maju_back.chat.dto.ChatSpeechHabit;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatReplyServiceTest {

    private final ChatReplyGenerator chatReplyGenerator = mock(ChatReplyGenerator.class);
    private final ChatMessageRepository chatMessageRepository = mock(ChatMessageRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final TransactionTemplate transactionTemplate = mock(TransactionTemplate.class);

    private final ChatReplyService service = new ChatReplyService(
            chatReplyGenerator, chatMessageRepository, entityManager, transactionTemplate);

    private final ChatReplyJob job = new ChatReplyJob(7L, 1L, 10L, 11L, "안녕",
            new ChatReplyPersona("엄마", "딸", "엄마", null, null, null, ChatSpeechHabit.NONE));

    {
        // 트랜잭션 템플릿은 받은 작업을 그대로 실행하게 합니다.
        when(transactionTemplate.execute(any())).thenAnswer(
                invocation -> invocation.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
    }

    // 방 1의 답변 행(11)을 만듭니다. 처음에는 내용이 없고 실패 상태입니다.
    private ChatMessage pendingReply() {
        ChatRoom room = ChatRoom.builder().build();
        ReflectionTestUtils.setField(room, "id", 1L);
        ChatMessage reply = ChatMessage.builder()
                .chatRoom(room).senderType("PERSONA").messageType("TEXT").clientRequestId("reply-11").build();
        ReflectionTestUtils.setField(reply, "id", 11L);
        return reply;
    }

    @Test
    void generatedTextFillsPendingReply() {
        ChatMessage reply = pendingReply();
        when(chatReplyGenerator.generate(job)).thenReturn("왔어?");
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L)).thenReturn(Optional.of(reply));

        Optional<ChatLastMessageResponse> result = service.reply(job);

        assertEquals("왔어?", result.orElseThrow().content());
        assertTrue(result.orElseThrow().sent());
        assertTrue(reply.isStatus());
    }

    @Test
    void generatorFailureLeavesReplyFailedWithoutTransaction() {
        when(chatReplyGenerator.generate(job)).thenThrow(new IllegalStateException("LLM 장애"));

        assertTrue(service.reply(job).isEmpty());
        verifyNoInteractions(transactionTemplate, chatMessageRepository);
    }

    @Test
    void deletedReplyReturnsEmpty() {
        when(chatReplyGenerator.generate(job)).thenReturn("왔어?");
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L)).thenReturn(Optional.empty());

        assertTrue(service.reply(job).isEmpty());
    }

    @Test
    void alreadyFilledReplyIsNotOverwritten() {
        ChatMessage reply = pendingReply();
        reply.completeReply("먼저 채운 답");
        when(chatReplyGenerator.generate(job)).thenReturn("나중 답");
        when(chatMessageRepository.findByIdAndChatRoomId(11L, 1L)).thenReturn(Optional.of(reply));

        assertEquals("먼저 채운 답", service.reply(job).orElseThrow().content());
    }
}
