package web.mvc.maju_back.chat.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import web.mvc.maju_back.chat.domain.ChatEmbbed;

/** chat_embbed(대화 묶음 벡터) 저장소입니다. */
public interface ChatEmbbedRepository extends JpaRepository<ChatEmbbed, Integer> {

    /** 방의 묶음을 메시지 순서대로 조회합니다. 처리된 범위와 빠진 구간을 찾을 때 씁니다. */
    List<ChatEmbbed> findByChatRoomIdOrderByStartMessageIdAsc(Long chatRoomId);

    /**
     * M-02: 어떤 묶음 범위에도 들어 있지 않은 정상 전송 TEXT·IMAGE 메시지 중 가장 앞 번호를 찾습니다.
     * 중간 묶음이 지워져 생긴 빈 구간이 있으면 그 구간의 시작이, 없으면 마지막 묶음 뒤 첫 메시지가 나옵니다.
     */
    @Query("""
              select min(m.id) from ChatMessage m
              where m.chatRoom.id = :roomId
                and m.status = true
                and m.messageType in ('TEXT', 'IMAGE')
                and m.senderType in :senderTypes
                and not exists (
                      select 1 from ChatEmbbed e
                      where e.chatRoom.id = :roomId
                        and m.id between e.startMessageId and e.endMessageId)
              """)
    Optional<Long> findFirstUncoveredMessageId(
            @Param("roomId") Long roomId,
            @Param("senderTypes") Collection<String> senderTypes);

    /** M-02: 기준 번호 뒤에서 시작하는 가장 가까운 묶음의 시작 번호를 찾습니다. 없으면 빈 구간이 열린 끝입니다. */
    @Query("""
              select min(e.startMessageId) from ChatEmbbed e
              where e.chatRoom.id = :roomId
                and e.startMessageId > :messageId
              """)
    Optional<Long> findNextChunkStart(@Param("roomId") Long roomId, @Param("messageId") Long messageId);

    /** M-02: 방에서 from~to 범위와 겹치는 묶음 수를 셉니다. 저장 직전 다른 실행의 선저장을 확인할 때 씁니다. */
    @Query("""
              select count(e) from ChatEmbbed e
              where e.chatRoom.id = :roomId
                and e.startMessageId <= :toMessageId
                and e.endMessageId >= :fromMessageId
              """)
    long countOverlapping(
            @Param("roomId") Long roomId,
            @Param("fromMessageId") Long fromMessageId,
            @Param("toMessageId") Long toMessageId);

    /** M-02: 메시지가 들어 있는 묶음을 지웁니다. 지운 행 수를 돌려줍니다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
              delete from ChatEmbbed e
              where e.chatRoom.id = :roomId
                and :messageId between e.startMessageId and e.endMessageId
              """)
    int deleteCovering(@Param("roomId") Long roomId, @Param("messageId") Long messageId);

    /**
     * M-01: 방의 묶음 중 질문 벡터와 코사인 거리가 가까운 순서로 limit개를 찾습니다.
     * 현재 질문 이후의 메시지가 섞인 묶음은 제외합니다. queryVector는 "[0.1,0.2,...]" 형식 문자열입니다.
     * pgvector 연산자(<=>)를 쓰므로 직접 쓴 SQL입니다.
     */
    @Query(value = """
              select e.id as id,
                     e.start_messege_id as startMessageId,
                     e.end_messege_id as endMessageId,
                     1 - (e.embbed <=> cast(:queryVector as vector)) as score
              from chat_embbed e
              where e.chat_rooms_id = :roomId
                and e.end_messege_id < :beforeMessageId
              order by e.embbed <=> cast(:queryVector as vector)
              limit :limit
              """, nativeQuery = true)
    List<ChatEmbbedSearchRow> searchNearest(
            @Param("roomId") Long roomId,
            @Param("beforeMessageId") Long beforeMessageId,
            @Param("queryVector") String queryVector,
            @Param("limit") int limit);

    /**
     * 처리할 묶음이 있는 활성 방 번호를 찾습니다. 묶음에 안 들어간 정상 전송 TEXT·IMAGE 메시지가 minCount개 이상이거나,
     * 중간 묶음이 지워져 마지막 묶음보다 앞에 빈 구간이 있는 방입니다. 방 번호 순서로, pageable 개수만큼 돌려줍니다.
     */
    @Query("""
              select m.chatRoom.id from ChatMessage m
              where m.chatRoom.status = 'ACTIVE'
                and m.chatRoom.deletedAt is null
                and m.status = true
                and m.messageType in ('TEXT', 'IMAGE')
                and m.senderType in :senderTypes
                and not exists (
                      select 1 from ChatEmbbed e
                      where e.chatRoom = m.chatRoom
                        and m.id between e.startMessageId and e.endMessageId)
              group by m.chatRoom.id
              having count(m) >= :minCount
                  or min(m.id) < coalesce(
                      (select max(e2.endMessageId) from ChatEmbbed e2 where e2.chatRoom.id = m.chatRoom.id), 0)
              order by m.chatRoom.id
              """)
    List<Long> findRoomIdsWithPendingMessages(
            @Param("senderTypes") Collection<String> senderTypes,
            @Param("minCount") long minCount,
            Pageable pageable);
}
