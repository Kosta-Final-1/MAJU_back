package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;

/**
 * M-02: 메시지 내용이 바뀌면(선택 후보 변경·실패 메시지 삭제 등) 그 메시지가 들어 있는 묶음 벡터를 지웁니다.
 * 지워진 자리는 다음 스케줄러 실행에서 빈 구간으로 찾아 다시 만듭니다.
 * 채팅 팀원의 A-14(후보 선택)·A-09(실패 메시지 삭제) 서비스가 자기 트랜잭션 안에서 호출하는 용도입니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatEmbbedInvalidator {

    private final EntityManager entityManager;
    private final ChatEmbbedRepository chatEmbbedRepository;

    /**
     * 방 행을 잠그고 messageId가 들어 있는 묶음을 지운 뒤 지운 행 수를 돌려줍니다.
     * 호출한 쪽 트랜잭션에 참여하므로, 그 트랜잭션이 끝날 때까지 같은 방의 묶음 저장(ChatEmbbedWriter)은 기다립니다.
     * 그래서 저장 쪽은 바뀐 내용을 다시 확인하게 되고, 옛 내용으로 만든 벡터가 저장되지 않습니다.
     */
    @Transactional
    public int invalidate(Long roomId, Long messageId) {
        entityManager.find(ChatRoom.class, roomId, LockModeType.PESSIMISTIC_WRITE);
        int deleted = chatEmbbedRepository.deleteCovering(roomId, messageId);
        log.info("대화 묶음 무효화 roomId={}, messageId={}, deleted={}", roomId, messageId, deleted);
        return deleted;
    }
}
