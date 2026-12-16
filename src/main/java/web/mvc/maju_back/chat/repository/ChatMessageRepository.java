package web.mvc.maju_back.chat.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import web.mvc.maju_back.chat.domain.ChatMessage;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    /** 메시지가 해당 방에 속하고 지정한 발신자가 보낸 것인지 확인합니다. */
    boolean existsByIdAndChatRoomIdAndSenderType(Long id, Long chatRoomId, String senderType);

    /** 방에서 정상 전송된(status=true) 메시지 중 번호가 가장 큰 것, 즉 마지막 메시지를 찾습니다. */
    Optional<ChatMessage> findFirstByChatRoomIdAndStatusTrueOrderByIdDesc(Long chatRoomId);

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

    /**
     * M-02: 기준 번호 다음부터 정상 전송된 TEXT 메시지를 오래된 순서로 조회합니다. 개수는 pageable로 제한합니다.
     * 아직 대화 묶음 벡터로 저장되지 않은 메시지를 읽을 때 씁니다.
     */
    @Query("""
              select m from ChatMessage m
              where m.chatRoom.id = :roomId
                and m.id > :afterMessageId
                and m.status = true
                and m.messageType = 'TEXT'
                and m.senderType in :senderTypes
              order by m.id asc
              """)
    List<ChatMessage> findChunkCandidates(
            @Param("roomId") Long roomId,
            @Param("afterMessageId") Long afterMessageId,
            @Param("senderTypes") Collection<String> senderTypes,
            Pageable pageable);

    /** A-05 첫 페이지: 방의 메시지를 최신순으로 조회합니다. */
    List<ChatMessage> findByChatRoomIdOrderByIdDesc(Long chatRoomId, Pageable pageable);

    /** A-05 다음 페이지: 기준 번호보다 이전(작은) 메시지를 최신순으로 조회합니다. */
    List<ChatMessage> findByChatRoomIdAndIdLessThanOrderByIdDesc(Long chatRoomId, Long id, Pageable pageable);

    /** 메시지가 해당 방에 속하는지 확인합니다. */
    boolean existsByIdAndChatRoomId(Long id, Long chatRoomId);

    /** 같은 방에서 같은 발신자가 같은 요청 번호로 보낸 메시지를 찾습니다. */
    Optional<ChatMessage> findByChatRoomIdAndSenderTypeAndClientRequestId(Long chatRoomId, String senderType, String clientRequestId);

}