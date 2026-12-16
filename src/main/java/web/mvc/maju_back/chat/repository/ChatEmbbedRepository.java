package web.mvc.maju_back.chat.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.chat.domain.ChatEmbbed;

/** chat_embbed(대화 묶음 벡터) 저장소입니다. */
public interface ChatEmbbedRepository extends JpaRepository<ChatEmbbed, Integer> {

    /** 방의 묶음을 메시지 순서대로 조회합니다. 처리된 범위와 빠진 구간을 찾을 때 씁니다. */
    List<ChatEmbbed> findByChatRoomIdOrderByStartMessageIdAsc(Long chatRoomId);

    /** 방에서 이미 묶음으로 저장된 마지막 메시지 번호를 찾습니다. 저장된 묶음이 없으면 빈 값입니다. */
    @Query("select max(e.endMessageId) from ChatEmbbed e where e.chatRoom.id = :roomId")
    Optional<Long> findLastEndMessageId(@Param("roomId") Long roomId);

    /**
     * 저장된 마지막 묶음 뒤로 정상 전송된 TEXT 메시지가 minCount개 이상 쌓인 활성 방 번호를 찾습니다.
     * 오래 기다린 방부터 처리하도록 방 번호 순서로 돌려주며, 개수는 pageable로 제한합니다.
     */
    @Query("""
              select m.chatRoom.id from ChatMessage m
              where m.chatRoom.status = 'ACTIVE'
                and m.chatRoom.deletedAt is null
                and m.status = true
                and m.messageType = 'TEXT'
                and m.senderType in :senderTypes
                and m.id > coalesce(
                      (select max(e.endMessageId) from ChatEmbbed e where e.chatRoom = m.chatRoom), 0)
              group by m.chatRoom.id
              having count(m) >= :minCount
              order by m.chatRoom.id
              """)
    List<Long> findRoomIdsWithPendingMessages(
            @Param("senderTypes") Collection<String> senderTypes,
            @Param("minCount") long minCount,
            Pageable pageable);
}
