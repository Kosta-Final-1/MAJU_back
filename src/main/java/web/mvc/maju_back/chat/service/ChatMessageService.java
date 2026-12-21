package web.mvc.maju_back.chat.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatMessageText;
import web.mvc.maju_back.chat.domain.ChatReadPosition;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.dto.ChatMessageDetailResponse;
import web.mvc.maju_back.chat.dto.ChatMessageListResponse;
import web.mvc.maju_back.chat.dto.ChatMessageSearchItem;
import web.mvc.maju_back.chat.dto.ChatMessageSearchResponse;
import web.mvc.maju_back.chat.dto.ChatMessageSendRequest;
import web.mvc.maju_back.chat.dto.ChatMessageSendResponse;
import web.mvc.maju_back.chat.dto.ChatReadRequest;
import web.mvc.maju_back.chat.dto.ChatReadResponse;
import web.mvc.maju_back.chat.dto.ChatReplyJob;
import web.mvc.maju_back.chat.dto.ChatReplyPersona;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomInactiveException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.exception.IdempotencyConflictException;
import web.mvc.maju_back.chat.exception.InvalidCursorException;
import web.mvc.maju_back.chat.exception.InvalidMessagePositionException;
import web.mvc.maju_back.chat.exception.InvalidMessageRequestException;
import web.mvc.maju_back.chat.exception.InvalidQueryException;
import web.mvc.maju_back.chat.exception.InvalidReadPositionException;
import web.mvc.maju_back.chat.exception.MessageDeleteNotAllowedException;
import web.mvc.maju_back.chat.exception.NotAiMessageException;
import web.mvc.maju_back.chat.exception.UnsupportedMessageTypeException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatReadPositionRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;
import web.mvc.maju_back.image.domain.Image;
import web.mvc.maju_back.image.exception.ImageNotFoundException;
import web.mvc.maju_back.image.repository.ImageRepository;
import web.mvc.maju_back.persona.domain.PersonaStatus;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ChatMessageService {

    // IMAGE 메시지의 사진 번호. 채팅 API는 ID를 숫자 문자열로 받는다.
    private static final Pattern IMAGE_ID_PATTERN = Pattern.compile("[1-9][0-9]{0,17}");
    // 답장을 만들기 전 빈 답변 행의 내용. TEXT 메시지는 content가 NULL이면 안 된다.
    private static final String PENDING_REPLY_CONTENT = "";

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatReplyService chatReplyService;
    private final ChatReadPositionRepository chatReadPositionRepository;
    private final EntityManager entityManager;
    private final ChatSelectedContentResolver chatSelectedContentResolver;
    private final TransactionTemplate transactionTemplate;
    private final ImageRepository imageRepository;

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
        List<ChatLastMessageResponse> items = new ArrayList<>(chatSelectedContentResolver.toResponses(page));
        Collections.reverse(items);

        return new ChatMessageListResponse(items, nextCursor, hasMore);
    }

    /** A-11 대화 키워드 검색 */
    @Transactional(readOnly = true)
    public ChatMessageSearchResponse searchMessages(Long memberId, Long roomId, String keyword, String cursor, int size) {
        // 1) 검색어 검사
        if (keyword == null || keyword.isBlank() || keyword.length() > 100) {
            throw new InvalidQueryException("검색어는 1~100자여야 합니다.");
        }

        // 2) 내 방 확인 (A-05 58번째 줄을 그대로 복사)
        chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId)
                .orElseThrow(ChatRoomNotFoundException::new);

        // 3) size를 1~100으로 맞춥니다. (A-05의 66번째 줄을 그대로 복사)
        int pageSize = Math.max(1, Math.min(size, 100));

// 4) 커서(마지막으로 본 메시지 번호)가 있으면 확인합니다.
        Long boundaryId = null;
        if (cursor != null) {
            try {
                boundaryId = Long.parseLong(cursor);
            } catch (NumberFormatException e) {
                throw new InvalidCursorException();
            }
            if (!chatMessageRepository.existsByIdAndChatRoomId(boundaryId, roomId)) {
                throw new InvalidCursorException();
            }
        }
        // 5) 검색: 기준 번호가 없으면 첫 페이지, 있으면 그 번호보다 오래된 메시지부터 (size+1개)
        Pageable pageable = PageRequest.of(0, pageSize + 1);
        List<String> senderTypes = List.of("USER", "PERSONA");
        List<ChatMessage> found;
        if (boundaryId == null) {
            found = chatMessageRepository.findByChatRoomIdAndStatusTrueAndMessageTypeAndSenderTypeInAndContentContainingIgnoreCaseOrderByIdDesc(roomId, "TEXT", senderTypes, keyword, pageable);
        } else {
            found = chatMessageRepository.findByChatRoomIdAndIdLessThanAndStatusTrueAndMessageTypeAndSenderTypeInAndContentContainingIgnoreCaseOrderByIdDesc(roomId, boundaryId, "TEXT", senderTypes, keyword, pageable);
        }

// 6) 더 있는지 확인하고 요청한 개수만 남깁니다.
        boolean hasMore = found.size() > pageSize;
        List<ChatMessage> page = hasMore ? found.subList(0, pageSize) : found;
        String nextCursor = hasMore ? String.valueOf(page.get(page.size() - 1).getId()) : null;

        List<ChatMessageSearchItem> items = page.stream().map(ChatMessageSearchItem::from).toList();
        return new ChatMessageSearchResponse(items, nextCursor, hasMore);
    }

    /**
     * A-06 입력 검사. 잘못되면 예외를 던집니다.
     */
    private void validateSendRequest(ChatMessageSendRequest request) {
        if (request == null) {
            throw new InvalidMessageRequestException("요청 본문이 필요합니다.");
        }

        // 1) clientRequestId는 UUID 모양이어야 합니다.
        if (request.clientRequestId() == null) {
            throw new InvalidMessageRequestException("clientRequestId가 필요합니다.");
        }
        try {
            UUID parsed = UUID.fromString(request.clientRequestId());
            if (!parsed.toString().equalsIgnoreCase(request.clientRequestId())) {
                throw new InvalidMessageRequestException("clientRequestId는 UUID 형식이어야 합니다.");
            }
        } catch (IllegalArgumentException e) {
            throw new InvalidMessageRequestException("clientRequestId는 UUID 형식이어야 합니다.");
        }

        // 2) messageType은 TEXT와 IMAGE(추억 앨범 사진)만 허용합니다.
        if (request.messageType() == null) {
            throw new InvalidMessageRequestException("messageType이 필요합니다.");
        }
        boolean image = "IMAGE".equals(request.messageType());
        if (!image && !"TEXT".equals(request.messageType())) {
            throw new UnsupportedMessageTypeException("TEXT나 IMAGE만 보낼 수 있습니다.");
        }

        // 3) IMAGE는 숫자 문자열 imageId가 필요합니다. TEXT에는 imageId를 보내지 않습니다.
        if (image && (request.imageId() == null || !IMAGE_ID_PATTERN.matcher(request.imageId()).matches())) {
            throw new InvalidMessageRequestException("IMAGE 메시지에는 imageId가 필요합니다.");
        }
        if (!image && request.imageId() != null) {
            throw new InvalidMessageRequestException("TEXT 메시지에는 imageId를 보낼 수 없습니다.");
        }

        // 4) content는 4000자를 넘으면 안 됩니다. TEXT는 공백만 있으면 안 되고, IMAGE는 비워도 됩니다.
        if (!image && (request.content() == null || request.content().isBlank())) {
            throw new InvalidMessageRequestException("content가 필요합니다.");
        }
        if (request.content() != null && request.content().length() > 4000) {
            throw new InvalidMessageRequestException("content는 4000자 이하여야 합니다.");
        }

    }

    /**
     * A-06 메시지 전송. 트랜잭션을 세 단계로 나눕니다.
     * 1) 방을 잠그고 사용자 메시지와 대기 중인 답변 행(status=false)을 저장한 뒤 바로 커밋합니다.
     * 2) 잠금 밖에서 LLM으로 답장을 만듭니다.
     * 3) 짧은 트랜잭션으로 답변 행을 채웁니다. 실패하면 답변 행은 실패 상태로 남고 A-08로 다시 처리합니다.
     */
    public ChatMessageSendResponse sendMessage(Long memberId, Long roomId, ChatMessageSendRequest request) {
        // 1) 입력 검사
        validateSendRequest(request);

        // 2) 저장 단계(트랜잭션)
        PreparedSend prepared = transactionTemplate.execute(status -> prepareSend(memberId, roomId, request));

        // 같은 요청 번호로 이미 처리했으면 그 결과를 그대로 돌려줍니다.
        if (prepared.job() == null) {
            return prepared.response();
        }

        // 3) 답장 만들기(잠금 밖)와 채우기. 실패하면 대기 중인 답변 행(sent=false)을 그대로 돌려줍니다.
        ChatLastMessageResponse reply = chatReplyService.reply(prepared.job())
                .orElse(prepared.response().assistantMessage());
        return new ChatMessageSendResponse(prepared.response().userMessage(), reply);
    }

    // 저장 단계의 결과. job이 null이면 이미 처리한 요청이라 답장을 만들지 않는다.
    private record PreparedSend(ChatMessageSendResponse response, ChatReplyJob job) {
    }

    // 방을 잠그고 확인한 뒤 사용자 메시지와 대기 중인 답변 행을 저장한다. transactionTemplate 안에서만 부른다.
    private PreparedSend prepareSend(Long memberId, Long roomId, ChatMessageSendRequest request) {
        // 2) 내 방인지 확인합니다. 없으면 404
        ChatRoom room = chatRoomRepository
                .findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId)
                .orElseThrow(ChatRoomNotFoundException::new);

        // 2-2) 재처리·삭제와 겹치지 않게 방 행을 잠급니다.
        entityManager.find(ChatRoom.class, roomId, LockModeType.PESSIMISTIC_WRITE);

        // 3) 방과 페르소나가 활성인지 확인합니다. 아니면 409
        if (!"ACTIVE".equals(room.getStatus()) || room.getPersona().getStatus() != PersonaStatus.ACTIVE) {
            throw new ChatRoomInactiveException("사용할 수 없는 채팅방입니다.");
        }

        // 3-2) 같은 요청 번호로 이미 보낸 메시지가 있는지 확인합니다.
        Optional<ChatMessage> existing = chatMessageRepository
                .findByChatRoomIdAndSenderTypeAndClientRequestId(roomId, "USER", request.clientRequestId());
        if (existing.isPresent()) {
            ChatMessage old = existing.get();
            // 종류·내용·사진이 다르면 번호표를 잘못 쓴 것이므로 409
            if (!sameRequest(request, old)) {
                throw new IdempotencyConflictException("같은 요청 번호로 다른 내용이 전송되었습니다.");
            }
            // 같은 내용이면 이미 처리한 결과를 그대로 돌려줍니다.
            ChatMessage oldReply = chatMessageRepository
                    .findByChatRoomIdAndSenderTypeAndClientRequestId(roomId, "PERSONA", replyRequestId(old.getClientRequestId()))
                    .orElse(null);
            return new PreparedSend(new ChatMessageSendResponse(
                    ChatLastMessageResponse.from(old),
                    oldReply == null ? null : chatSelectedContentResolver.toResponses(List.of(oldReply)).getFirst()),
                    null);
        }

        // 3-3) IMAGE는 이 방 페르소나의 추억 앨범에 있는 사진만 보낼 수 있습니다. 없으면 404(IMAGE_NOT_FOUND)
        Image albumPhoto = null;
        if ("IMAGE".equals(request.messageType())) {
            albumPhoto = imageRepository
                    .findByIdAndPersonaIdAndDeletedAtIsNull(Long.valueOf(request.imageId()), room.getPersona().getId())
                    .orElseThrow(ImageNotFoundException::new);
        }

        // 4) 사용자 메시지를 저장하고 성공 도장을 찍습니다. IMAGE의 빈 content는 null로 저장합니다.
        ChatMessage userMessage = ChatMessage.builder()
                .chatRoom(room)
                .senderType("USER")
                .messageType(request.messageType())
                .image(albumPhoto)
                .content(blankToNull(request.content()))
                .clientRequestId(request.clientRequestId())
                .build();
        ChatMessage saved = chatMessageRepository.save(userMessage);
        saved.markSent();

        // 5) 내용이 빈 답변 행을 실패 상태로 먼저 저장합니다. 요청 번호는 서버가 따로 만든 UUID를 씁니다.
        // DB 검사 제약(chk_chat_messages_payload)이 TEXT 메시지의 content NULL을 막으므로 빈 글자로 둡니다.
        ChatMessage assistantMessage = ChatMessage.builder()
                .chatRoom(room)
                .senderType("PERSONA")
                .messageType("TEXT")
                .content(PENDING_REPLY_CONTENT)
                .clientRequestId(replyRequestId(request.clientRequestId()))
                .build();
        ChatMessage savedReply = chatMessageRepository.save(assistantMessage);

        // 6) 잠금 밖에서 쓸 값만 담습니다.
        ChatReplyJob job = new ChatReplyJob(memberId, roomId, saved.getId(), savedReply.getId(),
                ChatMessageText.forQuestion(saved), ChatReplyPersona.from(room.getPersona().getPersonaInfo()));
        return new PreparedSend(new ChatMessageSendResponse(
                ChatLastMessageResponse.from(saved),
                ChatLastMessageResponse.from(savedReply)), job);
    }

    // 같은 요청 번호로 다시 온 요청이 처음 요청과 같은지 봅니다(종류, 내용, 사진 번호).
    private boolean sameRequest(ChatMessageSendRequest request, ChatMessage old) {
        Long oldImageId = old.getImage() == null ? null : old.getImage().getId();
        Long newImageId = request.imageId() == null ? null : Long.valueOf(request.imageId());
        return request.messageType().equals(old.getMessageType())
                && Objects.equals(blankToNull(request.content()), old.getContent())
                && Objects.equals(newImageId, oldImageId);
    }

    // 사진 메시지의 함께 보낸 말이 비었으면 null로 둡니다. TEXT는 검사에서 이미 빈 값을 막았습니다.
    private static String blankToNull(String content) {
        return content == null || content.isBlank() ? null : content;
    }

    /**
     * 사용자 요청 번호에서 답변 메시지의 요청 번호를 항상 같은 값으로 계산합니다.
     */
    private String replyRequestId(String userRequestId) {
        return UUID.nameUUIDFromBytes(("reply:" + userRequestId).getBytes(StandardCharsets.UTF_8)).toString();
    }

    /**
     * A-07 AI 답변 메시지 한 개 조회. 후보 기능이 생기기 전까지 candidates는 빈 목록입니다.
     */
    @Transactional(readOnly = true)
    public ChatMessageDetailResponse getMessage(Long memberId, Long roomId, Long messageId) {
        // 1) 내 방인지 확인합니다. 없으면 404
        chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId).orElseThrow(ChatRoomNotFoundException::new);

        // 2) 그 방의 메시지를 찾습니다. 없거나 다른 방의 메시지면 404
        ChatMessage message = chatMessageRepository
                .findByIdAndChatRoomId(messageId, roomId)
                .orElseThrow(ChatMessageNotFoundException::new);

        // 3) 페르소나가 보낸 답변이 아니면 409
        if (!"PERSONA".equals(message.getSenderType())) {
            throw new NotAiMessageException("페르소나 답변 메시지가 아닙니다.");
        }

        ChatSelectedContentRow selected = chatSelectedContentResolver
                .findSelected(List.of(message)).get(message.getId());
        return ChatMessageDetailResponse.from(message, selected, List.of());
    }

    /**
     * A-09 실패 메시지 삭제. 방의 마지막 메시지이면서 실패(status=false)인 행만 실제로 지웁니다.
     * 후보·선택·기억 참조 검사는 해당 기능이 생기면 보강합니다.
     */
    @Transactional
    public void deleteMessage(Long memberId, Long roomId, Long messageId) {
        // 1) 내 방인지 확인합니다. 없으면 404
        chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId)
                .orElseThrow(ChatRoomNotFoundException::new);

        // 2) 삭제와 새 메시지가 겹치지 않게 방 행을 잠급니다.
        entityManager.find(ChatRoom.class, roomId, LockModeType.PESSIMISTIC_WRITE);

        // 3) 그 방의 메시지를 찾습니다. 없거나 다른 방의 메시지면 404
        ChatMessage message = chatMessageRepository.findByIdAndChatRoomId(messageId, roomId)
                .orElseThrow(ChatMessageNotFoundException::new);

        // 4) 성공한 메시지는 지울 수 없습니다. 409
        if (message.isStatus()) {
            throw new MessageDeleteNotAllowedException("실패한 메시지만 삭제할 수 있습니다.");
        }

        // 5) 뒤에 이어진 메시지가 있으면 지울 수 없습니다. 409
        if (chatMessageRepository.existsByChatRoomIdAndIdGreaterThan(roomId, messageId)) {
            throw new MessageDeleteNotAllowedException("뒤에 이어진 메시지가 있어 삭제할 수 없습니다.");
        }

        chatMessageRepository.delete(message);
    }

    @Transactional
    public ChatReadResponse markRead(Long memberId, Long roomId, ChatReadRequest request) {
        // 1) 요청 검사: 숫자이고 1 이상인지
        long lastReadId = parseReadPosition(request);

        // 2) 내 방 확인 (A-07과 같은 방식)
        ChatRoom room = chatRoomRepository.findByIdAndPersonaMemberIdAndDeletedAtIsNullAndPersonaDeletedAtIsNull(roomId, memberId)
                .orElseThrow(ChatRoomNotFoundException::new);

        // 2-2) 같은 방의 읽음 처리를 한 번에 하나씩만 하도록 방 행을 잠급니다.
        entityManager.find(ChatRoom.class, roomId, LockModeType.PESSIMISTIC_WRITE);

        // 3) 같은 방의 완료 메시지인지 확인
        ChatMessage message = chatMessageRepository.findByIdAndChatRoomId(lastReadId, roomId)
                .orElseThrow(() -> new InvalidReadPositionException("이 채팅방의 메시지가 아닙니다."));
        if (!message.isStatus()) {
            throw new InvalidReadPositionException("아직 전송이 완료되지 않은 메시지는 읽음 위치로 지정할 수 없습니다.");
        }

        // 4) 지금 책갈피 조회
        List<ChatReadPosition> positions = chatReadPositionRepository.findAllByIdChatRoomId(roomId);

        // 5) 지금 책갈피보다 앞으로 가는 요청이면 옮기지 않고 기존 위치를 유지
        long currentReadId = positions.stream()
                .mapToLong(p -> p.getId().getLastMessageId())
                .max()
                .orElse(0L);

        if (lastReadId > currentReadId) {
            chatReadPositionRepository.deleteByIdChatRoomId(roomId);
            chatReadPositionRepository.flush();
            chatReadPositionRepository.save(new ChatReadPosition(roomId, lastReadId));
            currentReadId = lastReadId;
        }

        // 6) 안 읽은 개수 계산 후 응답
        long unreadCount = chatMessageRepository.countByChatRoomIdAndSenderTypeAndStatusTrueAndIdGreaterThan(roomId, "PERSONA", currentReadId);
        return new ChatReadResponse(String.valueOf(roomId), String.valueOf(currentReadId), unreadCount);
    }

    private long parseReadPosition(ChatReadRequest request) {
        if (request == null || request.lastReadMessageId() == null) {
            throw new InvalidReadPositionException("읽음 위치를 입력해 주세요.");
        }
        try {
            long id = Long.parseLong(request.lastReadMessageId());
            if (id <= 0) {
                throw new InvalidReadPositionException("읽음 위치는 1 이상의 메시지 번호여야 합니다.");
            }
            return id;
        } catch (NumberFormatException e) {
            throw new InvalidReadPositionException("읽음 위치는 숫자 형식의 메시지 번호여야 합니다.");
        }
    }


}



