package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;

/** ChatEmbbedInvalidator가 방을 잠근 뒤 메시지가 든 묶음을 지우고, 호출한 쪽 트랜잭션에 참여하는지 확인하는 테스트 */
class ChatEmbbedInvalidatorTest {

    private final EntityManager entityManager = mock(EntityManager.class);
    private final ChatEmbbedRepository chatEmbbedRepository = mock(ChatEmbbedRepository.class);
    private final ChatEmbbedInvalidator invalidator = new ChatEmbbedInvalidator(entityManager, chatEmbbedRepository);

    /** 방 행을 먼저 잠그고, 그다음 메시지가 든 묶음을 지운 수를 돌려준다. */
    @Test
    void locksRoomThenDeletesCoveringChunk() {
        when(chatEmbbedRepository.deleteCovering(10L, 45L)).thenReturn(1);

        int deleted = invalidator.invalidate(10L, 45L);

        assertEquals(1, deleted);
        InOrder order = inOrder(entityManager, chatEmbbedRepository);
        order.verify(entityManager).find(ChatRoom.class, 10L, LockModeType.PESSIMISTIC_WRITE);
        order.verify(chatEmbbedRepository).deleteCovering(10L, 45L);
    }

    /** 호출한 서비스의 트랜잭션에 참여하도록 기본 전파(REQUIRED)를 쓴다. */
    @Test
    void joinsCallerTransaction() throws NoSuchMethodException {
        Transactional transactional = ChatEmbbedInvalidator.class
                .getMethod("invalidate", Long.class, Long.class)
                .getAnnotation(Transactional.class);

        assertTrue(transactional != null && transactional.propagation() == Propagation.REQUIRED);
    }
}
