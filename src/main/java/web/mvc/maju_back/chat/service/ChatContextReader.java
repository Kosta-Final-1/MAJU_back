package web.mvc.maju_back.chat.service;

import java.util.List;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatContextSnapshot;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.persona.domain.PersonaStatus;

/**
 * M-01 문맥 구성의 DB 읽기를 짧은 읽기 전용 트랜잭션 하나로 처리합니다.
 * 임베딩 서버 호출 같은 외부 호출 동안 DB 연결을 붙잡지 않도록 ChatContextService와 클래스를 나눴습니다.
 */
@Service
@RequiredArgsConstructor
public class ChatContextReader {

    private static final String USER_SENDER_TYPE = "USER";
    private static final String PERSONA_SENDER_TYPE = "PERSONA";
    // 최근 대화에 넣을 발신자. SYSTEM은 제외합니다(2026-12-14 결정).
    static final List<String> RECENT_SENDER_TYPES = List.of(USER_SENDER_TYPE, PERSONA_SENDER_TYPE);
    // 시작값입니다. 묶음 크기 20개의 두 배로, 아직 임베딩되지 않은 구간을 덮습니다.
    private static final int RECENT_MESSAGE_LIMIT = 40;

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatSelectedContentResolver chatSelectedContentResolver;

    /** 소유와 질문 메시지를 확인하고, 질문 이전의 최근 대화를 읽어 값만 담아 돌려줍니다. */
    @Transactional(readOnly = true)
    public ChatContextSnapshot read(Long roomId, Long memberId, Long beforeMessageId) {
        ChatRoom chatRoom = validateAccess(roomId, memberId, beforeMessageId);
        List<ChatContextMessage> recentMessages = findRecentMessages(roomId, beforeMessageId);

        return new ChatContextSnapshot(
                String.valueOf(chatRoom.getId()),
                String.valueOf(chatRoom.getPersona().getId()),
                recentMessages);
    }

    /** 요청 회원이 방에 접근할 수 있고 질문 메시지가 그 방의 USER 메시지인지 확인한 뒤 방을 반환합니다. */
    private ChatRoom validateAccess(Long roomId, Long memberId, Long beforeMessageId) {
        ChatRoom chatRoom = chatRoomRepository
                .findAccessibleRoom(roomId, memberId, PersonaStatus.ACTIVE, MemberStatus.ACTIVE)
                .orElseThrow(ChatRoomNotFoundException::new);

        boolean isUserQuestion = chatMessageRepository
                .existsByIdAndChatRoomIdAndSenderType(beforeMessageId, roomId, USER_SENDER_TYPE);
        if (!isUserQuestion) {
            throw new ChatMessageNotFoundException();
        }
        return chatRoom;
    }

    /** 질문 이전의 최근 대화를 오래된 순서로 반환합니다. 선택된 피드백 후보가 있으면 내용만 후보로 바꿉니다. */
    private List<ChatContextMessage> findRecentMessages(Long roomId, Long beforeMessageId) {
        List<ChatMessage> newestFirst = chatMessageRepository.findRecentMessages(
                roomId, beforeMessageId, RECENT_SENDER_TYPES, PageRequest.of(0, RECENT_MESSAGE_LIMIT));

        return chatSelectedContentResolver.resolve(newestFirst.reversed());
    }
}
