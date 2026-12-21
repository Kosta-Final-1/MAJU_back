package web.mvc.maju_back.chat.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.chat.domain.ChatReadPosition;
import web.mvc.maju_back.chat.domain.ChatReadPositionId;

import java.util.List;

public interface ChatReadPositionRepository extends JpaRepository<ChatReadPosition, ChatReadPositionId> {
    /** 방의 읽음 위치를 찾습니다. 한 방에 한 행이 원칙이지만 여러 행이 있어도 받을 수 있게 목록으로 받습니다. */
    List<ChatReadPosition> findAllByIdChatRoomId(Long chatRoomId);

    /** 방의 읽음 위치를 모두 지웁니다. 새 위치를 넣기 전에 한 행만 남기려고 씁니다. */
    void deleteByIdChatRoomId(Long chatRoomId);
}
