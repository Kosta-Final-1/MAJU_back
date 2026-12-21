package web.mvc.maju_back.chat.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatRoomCreateResponse;
import web.mvc.maju_back.chat.dto.ChatRoomDetailResponse;
import web.mvc.maju_back.chat.dto.ChatRoomListResponse;
import web.mvc.maju_back.chat.dto.ChatRoomSummaryResponse;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.InvalidCursorException;
import web.mvc.maju_back.chat.exception.PersonaInactiveException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ChatRoomService {
    private final ChatRoomRepository chatRoomRepository;
    private final PersonaRepository personaRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatReadPositionRepository chatReadPositionRepository;
    private final ChatSelectedContentResolver chatSelectedContentResolver;

    // A-01 채팅방 생성·기존 방 재사용
    @Transactional
    public ChatRoomCreateResponse create(Long memberId, Long personaId) {
        // 내 페르소나인지 확인하면서 잠금 (동시에 방이 두 개 생기는 것 방지), 없으면 404
        Persona persona = personaRepository.findOwnedForUpdate(personaId, memberId).orElseThrow(PersonaNotFoundException::new);
        if (persona.getStatus() != PersonaStatus.ACTIVE) { // 사용 중(ACTIVE)이 아니면 409
            throw new PersonaInactiveException();
        }
        Optional<ChatRoom> found = chatRoomRepository.findByPersonaId(personaId); // 기존 방 찾기
        if (found.isPresent()) {
            ChatRoom room = found.get();
            return new ChatRoomCreateResponse(String.valueOf(room.getId()), String.valueOf(personaId), false); // 기존 방
        }
        ChatRoom newRoom = ChatRoom.builder().persona(persona).build(); // 새 방 만들기
        ChatRoom saved = chatRoomRepository.save(newRoom); // DB에 저장 (이때 방 번호가 생김)
        return new ChatRoomCreateResponse(String.valueOf(saved.getId()), String.valueOf(personaId), true); // 새 방
    }

    /**
     * A-02 채팅방 목록 조회. 최근 활동 순으로 size개씩 보내고, 다음 페이지는 cursor로 이어 받습니다.
     */
    @Transactional(readOnly = true)
    public ChatRoomListResponse getRooms(Long memberId, String cursor, int size) {
        int pageSize = Math.max(1, Math.min(size, 100)); // size를 1~100 안으로 맞춤
        Pageable pageable = PageRequest.of(0, pageSize + 1); // 다음 페이지 유무를 알기 위해 한 개 더 조회

        List<ChatRoom> rooms;
        if (cursor == null) { // 커서가 없으면 첫 페이지
            rooms = chatRoomRepository.findByPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNullOrderByUpdatedAtDescIdDesc(memberId, pageable);
        } else { // 커서가 있으면 그 지점보다 오래된 방부터
            Object[] parts = decodeCursor(cursor);
            rooms = chatRoomRepository.findNextPage(memberId, (Instant) parts[0], (Long) parts[1], pageable);
        }
        boolean hasMore = rooms.size() > pageSize; // 한 개 더 있으면 다음 페이지가 있음
        List<ChatRoom> page = hasMore ? rooms.subList(0, pageSize) : rooms; // 보낼 개수만 자르기
        String nextCursor = hasMore ? encodeCursor(page.get(page.size() - 1)) : null; // 보낸 마지막 방으로 다음 커서 생성

        // 방마다 마지막 메시지(정상 전송된 것 중 번호가 가장 큰 것)를 붙입니다. 메시지가 없으면 null
        // 선택한 후보는 방마다 조회하지 않고 마지막 메시지들을 모아 한 번에 조회합니다.
        Map<Long, ChatMessage> lastMessages = new HashMap<>();
        for (ChatRoom room : page) {
            chatMessageRepository.findFirstByChatRoomIdAndStatusTrueOrderByIdDesc(room.getId())
                    .ifPresent(message -> lastMessages.put(room.getId(), message));
        }
        Map<Long, ChatSelectedContentRow> selected =
                chatSelectedContentResolver.findSelected(new ArrayList<>(lastMessages.values()));

        List<ChatRoomSummaryResponse> items = page.stream()
                .map(room -> {
                    long lastReadId = findLastReadId(room.getId());
                    long unreadCount = chatMessageRepository.countByChatRoomIdAndSenderTypeAndStatusTrueAndIdGreaterThan(room.getId(), "PERSONA", lastReadId);
                    ChatMessage last = lastMessages.get(room.getId());
                    ChatLastMessageResponse lastMessage = last == null
                            ? null : ChatLastMessageResponse.from(last, selected.get(last.getId()));
                    return ChatRoomSummaryResponse.from(room, String.valueOf(lastReadId), lastMessage, unreadCount);
                })
                .toList();
        return new ChatRoomListResponse(items, nextCursor, hasMore);
    }

    /**
     * A-03 채팅방 상세 조회. 내 방이 아니거나 없거나 삭제됐으면 404. 읽음 기록이 없으면 "0"
     */
    @Transactional(readOnly = true)
    public ChatRoomDetailResponse getRoom(Long memberId, Long roomId) {
        ChatRoom room = chatRoomRepository
                .findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId)
                .orElseThrow(ChatRoomNotFoundException::new);
        long lastReadId = findLastReadId(roomId);
        return ChatRoomDetailResponse.from(room, String.valueOf(lastReadId));
    }

    /**
     * 방의 마지막 읽음 메시지 번호를 구합니다. 읽음 기록이 없으면 0
     */
    private long findLastReadId(Long roomId) {
        return chatReadPositionRepository.findAllByIdChatRoomId(roomId).stream()
                .mapToLong(p -> p.getId().getLastMessageId())
                .max()
                .orElse(0L);
    }

    // 커서 만들기: "수정시각_방번호" 형태의 글자 (정렬 기준인 수정시각과 방번호를 담습니다)
    private String encodeCursor(ChatRoom room) {
        return room.getUpdatedAt().toString() + "_" + room.getId();
    }

    // 커서 읽기: 글자를 (수정시각, 방번호)로 되돌립니다. 형식이 틀리면 400 INVALID_CURSOR
    private Object[] decodeCursor(String cursor) {
        try {
            String[] parts = cursor.split("_");
            return new Object[]{Instant.parse(parts[0]), Long.parseLong(parts[1])};
        } catch (Exception e) {
            throw new InvalidCursorException();
        }
    }

}

