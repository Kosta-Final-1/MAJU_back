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

    /**
     * 메시지가 해당 방에 속하고 지정한 발신자가 보낸 것인지 확인합니다.
     */
    boolean existsByIdAndChatRoomIdAndSenderType(Long id, Long chatRoomId, String senderType);

    /**
     * 방에서 정상 전송된(status=true) 메시지 중 번호가 가장 큰 것, 즉 마지막 메시지를 찾습니다.
     */
    Optional<ChatMessage> findFirstByChatRoomIdAndStatusTrueOrderByIdDesc(Long chatRoomId);

    /**
     * 질문 이전의 정상 전송된 TEXT·IMAGE(추억 앨범 사진) 메시지를 최신순으로 조회합니다. 개수는 pageable로 제한합니다.
     */
    @Query("""
            select m from ChatMessage m
            left join fetch m.image
            where m.chatRoom.id = :roomId
              and m.id < :beforeMessageId
              and m.status = true
              and m.messageType in ('TEXT', 'IMAGE')
              and m.senderType in :senderTypes
            order by m.id desc
            """)
    List<ChatMessage> findRecentMessages(
            @Param("roomId") Long roomId,
            @Param("beforeMessageId") Long beforeMessageId,
            @Param("senderTypes") Collection<String> senderTypes,
            Pageable pageable);

    /**
     * M-02: 기준 번호 다음부터 정상 전송된 TEXT·IMAGE 메시지를 오래된 순서로 조회합니다. 개수는 pageable로 제한합니다.
     * 아직 대화 묶음 벡터로 저장되지 않은 메시지를 읽을 때 씁니다.
     */
    @Query("""
            select m from ChatMessage m
            left join fetch m.image
            where m.chatRoom.id = :roomId
              and m.id > :afterMessageId
              and m.status = true
              and m.messageType in ('TEXT', 'IMAGE')
              and m.senderType in :senderTypes
            order by m.id asc
            """)
    List<ChatMessage> findChunkCandidates(
            @Param("roomId") Long roomId,
            @Param("afterMessageId") Long afterMessageId,
            @Param("senderTypes") Collection<String> senderTypes,
            Pageable pageable);

    /**
     * M-01: 검색된 묶음 범위(start~end)의 정상 전송된 TEXT·IMAGE 메시지를 오래된 순서로 조회합니다.
     */
    @Query("""
            select m from ChatMessage m
            left join fetch m.image
            where m.chatRoom.id = :roomId
              and m.id between :startMessageId and :endMessageId
              and m.status = true
              and m.messageType in ('TEXT', 'IMAGE')
              and m.senderType in :senderTypes
            order by m.id asc
            """)
    List<ChatMessage> findMessagesInRange(
            @Param("roomId") Long roomId,
            @Param("startMessageId") Long startMessageId,
            @Param("endMessageId") Long endMessageId,
            @Param("senderTypes") Collection<String> senderTypes);

    /**
     * M-01: 원본 메시지마다 현재 선택된 피드백 후보의 내용을 조회합니다.
     * select_feedback 엔티티가 아직 없어 직접 쓴 SQL로 읽기만 합니다. 한 원본에 선택 행이 여러 개면 가장 최근 것을 씁니다.
     */
    @Query(value = """
            select distinct on (sf.message_id)
                   sf.message_id as messageId,
                   sf.feedback_message_id as candidateId,
                   sfm.content as content
            from select_feedback sf
            join sample_feedback_message sfm on sfm.id = sf.feedback_message_id
            where sf.message_id in (:messageIds)
            order by sf.message_id, sf.updated_at desc, sf.id desc
            """, nativeQuery = true)
    List<ChatSelectedContentRow> findSelectedContents(@Param("messageIds") Collection<Long> messageIds);

    /**
     * A-05 첫 페이지: 방의 메시지를 최신순으로 조회합니다.
     */
    List<ChatMessage> findByChatRoomIdOrderByIdDesc(Long chatRoomId, Pageable pageable);

    /**
     * A-05 다음 페이지: 기준 번호보다 이전(작은) 메시지를 최신순으로 조회합니다.
     */
    List<ChatMessage> findByChatRoomIdAndIdLessThanOrderByIdDesc(Long chatRoomId, Long id, Pageable pageable);

    /** 재처리용: 이 답변 바로 앞에 있는 사용자 메시지 한 개를 찾습니다. */
    Optional<ChatMessage> findFirstByChatRoomIdAndIdLessThanAndSenderTypeOrderByIdDesc(Long chatRoomId, Long id, String senderType);

    /**
     * A-12 기준 번호보다 뒤(큰 번호) 메시지를 가까운 순서(번호가 작은 것부터)로 조회합니다.
     */
    List<ChatMessage> findByChatRoomIdAndIdGreaterThanOrderByIdAsc(Long chatRoomId, Long id, Pageable pageable);

    /**
     * 메시지가 해당 방에 속하는지 확인합니다.
     */
    boolean existsByIdAndChatRoomId(Long id, Long chatRoomId);

    /**
     * A-09 기준 번호보다 뒤(큰 번호)에 이어진 메시지가 같은 방에 있는지 확인합니다.
     */
    boolean existsByChatRoomIdAndIdGreaterThan(Long chatRoomId, Long id);

    /**
     * 같은 방에서 같은 발신자가 같은 요청 번호로 보낸 메시지를 찾습니다.
     */
    Optional<ChatMessage> findByChatRoomIdAndSenderTypeAndClientRequestId(Long chatRoomId, String senderType, String clientRequestId);

    /**
     * A-07 한 방 안의 메시지 한 개를 찾습니다. 다른 방의 메시지이거나 없으면 빈 값입니다.
     */
    Optional<ChatMessage> findByIdAndChatRoomId(Long id, Long chatRoomId);

    long countByChatRoomIdAndSenderTypeAndStatusTrueAndIdGreaterThan(Long chatRoomId, String senderType, Long id);

    List<ChatMessage> findByChatRoomIdAndStatusTrueAndMessageTypeAndSenderTypeInAndContentContainingIgnoreCaseOrderByIdDesc(
            Long chatRoomId, String messageType, Collection<String> senderTypes, String keyword, Pageable pageable);

    List<ChatMessage> findByChatRoomIdAndIdLessThanAndStatusTrueAndMessageTypeAndSenderTypeInAndContentContainingIgnoreCaseOrderByIdDesc(
            Long chatRoomId, Long beforeId, String messageType, Collection<String> senderTypes, String keyword, Pageable pageable);
}