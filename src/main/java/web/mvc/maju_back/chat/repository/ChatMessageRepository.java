package web.mvc.maju_back.chat.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import web.mvc.maju_back.chat.domain.ChatMessage;

import java.util.Collection;
import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** 메시지가 해당 방에 속하고 지정한 발신자가 보낸 것인지 확인합니다. */
    boolean existsByIdAndChatRoomIdAndSenderType(Long id, Long chatRoomId, String senderType);

    /** 질문 이전의 정상 전송된 TEXT 메시지를 최신순으로 조회합니다. 개수는 pageable로 제한합니다. */
    @Query("""
              select m from ChatMessage m
              where m.chatRoom.id = :roomId
                and m.id < :beforeMessageId
                and m.status = true
                and m.messageType = 'TEXT'
                and m.senderType in :senderTypes
              order by m.id desc
              """)
    List<ChatMessage> findRecentMessages(
            @Param("roomId") Long roomId,
            @Param("beforeMessageId") Long beforeMessageId,
            @Param("senderTypes") Collection<String> senderTypes,
            Pageable pageable);
}