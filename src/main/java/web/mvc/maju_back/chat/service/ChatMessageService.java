package web.mvc.maju_back.chat.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatMessageListResponse;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.InvalidCursorException;
import web.mvc.maju_back.chat.exception.InvalidMessagePositionException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChatMessageService {
    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;

    /**
     * A-05 대화 내역 조회
     */
    @Transactional(readOnly = true)
    public ChatMessageListResponse getMessages(
            Long memberId, Long roomId, String beforeMessageId, String cursor, int size) {
        // 1) 내 방인지 확인합니다. 없으면 404
        chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId).orElseThrow(ChatRoomNotFoundException::new);

        // 2) 두 기준을 같이 보내면 거절합니다.
        if (beforeMessageId != null && cursor != null) {
            throw new InvalidCursorException();
        }

        // 3) size를 1~100으로 맞춥니다.
        int pageSize = Math.max(1, Math.min(size, 100));
        // 4) 기준 번호를 정합니다. (null이면 맨 최신부터)
        Long boundaryId = null;
        if (beforeMessageId != null) {
            try {
                boundaryId = Long.parseLong(beforeMessageId);
            } catch (NumberFormatException e) {
                throw new InvalidMessagePositionException("기준 메시지 번호가 숫자가 아닙니다.");
            }
        }
        if (cursor != null) {
            try {
                boundaryId = Long.parseLong(cursor);
            } catch (NumberFormatException e) {
                throw new InvalidCursorException();
            }
        }

        // 5) 기준 번호가 이 방의 메시지인지 확인합니다.
        if (boundaryId != null && !chatMessageRepository.existsByIdAndChatRoomId(boundaryId, roomId)) {
            if (cursor != null) {
                throw new InvalidCursorException();
            }
            throw new InvalidMessagePositionException("다른 방의 메시지 번호입니다.");
        }

        // 6) 기준이 없으면 최신부터, 있으면 그 이전 메시지를 최신순으로 (size+1개)
        Pageable pageable = PageRequest.of(0, pageSize + 1);
        List<ChatMessage> found;
        if (boundaryId == null) {
            found = chatMessageRepository.findByChatRoomIdOrderByIdDesc(roomId, pageable);
        } else {
            found = chatMessageRepository.findByChatRoomIdAndIdLessThanOrderByIdDesc(roomId, boundaryId, pageable);
        }

        // 7) 더 있는지 확인하고, 요청한 개수만 남깁니다.
        boolean hasMore = found.size() > pageSize;
        List<ChatMessage> page = hasMore ? found.subList(0, pageSize) : found;

        // 8) 다음 책갈피: 이번 페이지에서 가장 오래된(마지막) 메시지 번호
        String nextCursor = hasMore ? String.valueOf(page.get(page.size() - 1).getId()) : null;

        // 9) 화면에는 오래된 것부터 보여 주므로 순서를 뒤집어 상자에 담습니다.
        List<ChatLastMessageResponse> items = new ArrayList<>(page.stream().map(ChatLastMessageResponse::from).toList());
        Collections.reverse(items);

        return new ChatMessageListResponse(items, nextCursor, hasMore);
    }
}


