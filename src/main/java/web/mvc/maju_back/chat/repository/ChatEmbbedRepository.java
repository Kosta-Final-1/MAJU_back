package web.mvc.maju_back.chat.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import web.mvc.maju_back.chat.domain.ChatEmbbed;

/** chat_embbed(대화 묶음 벡터) 저장소입니다. */
public interface ChatEmbbedRepository extends JpaRepository<ChatEmbbed, Integer> {

    /** 방의 묶음을 메시지 순서대로 조회합니다. 처리된 범위와 빠진 구간을 찾을 때 씁니다. */
    List<ChatEmbbed> findByChatRoomIdOrderByStartMessageIdAsc(Long chatRoomId);
}
