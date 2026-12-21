package web.mvc.maju_back.chat.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatMessageContextResponse;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatMessageContextService {
    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatSelectedContentResolver chatSelectedContentResolver;

    /**
     * A-12 검색 위치 주변 대화 조회. 기준 메시지 앞·뒤로 before·after개씩 보냅니다.
     */
    @Transactional(readOnly = true)
    public ChatMessageContextResponse getMessageContext(Long memberId, Long roomId, Long messageId, int before, int after) {
        // 1) before, after는 0~50 안으로 맞춥니다.
        int beforeSize = Math.max(0, Math.min(before, 50));
        int afterSize = Math.max(0, Math.min(after, 50));

        // 2) 내 방인지 확인합니다. 없으면 404
        chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId).orElseThrow(ChatRoomNotFoundException::new);

        // 3) 기준 메시지가 이 방에 있는지 확인합니다. 없으면 404
        ChatMessage anchor = chatMessageRepository.findByIdAndChatRoomId(messageId, roomId).orElseThrow(ChatMessageNotFoundException::new);

        // 4) 기준 앞쪽: 한 개 더 달라고 해서 "앞에 더 있나"를 알아냅니다.
        List<ChatMessage> beforeRows = chatMessageRepository.findByChatRoomIdAndIdLessThanOrderByIdDesc(roomId, messageId, PageRequest.of(0, beforeSize + 1));
        boolean hasBefore = beforeRows.size() > beforeSize;
        List<ChatMessage> beforePage = hasBefore ? beforeRows.subList(0, beforeSize) : beforeRows;

// 5) 기준 뒤쪽: 같은 방식으로 "뒤에 더 있나"를 알아냅니다.
        List<ChatMessage> afterRows = chatMessageRepository.findByChatRoomIdAndIdGreaterThanOrderByIdAsc(roomId, messageId, PageRequest.of(0, afterSize + 1));
        boolean hasAfter = afterRows.size() > afterSize;
        List<ChatMessage> afterPage = hasAfter ? afterRows.subList(0, afterSize) : afterRows;

// 6) 앞쪽은 큰 번호부터 왔으니 뒤집어서, 오래된 순으로 "앞쪽 + 기준 + 뒤쪽"을 합칩니다.
        List<ChatMessage> ordered = new ArrayList<>();
        for (int i = beforePage.size() - 1; i >= 0; i--) {
            ordered.add(beforePage.get(i));
        }
        ordered.add(anchor);
        ordered.addAll(afterPage);
        List<ChatLastMessageResponse> items = chatSelectedContentResolver.toResponses(ordered);

        return new ChatMessageContextResponse(String.valueOf(messageId), items, hasBefore, hasAfter);
    }
}
