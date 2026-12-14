package web.mvc.maju_back.chat.service;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatRoom;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatContextRequest;
import web.mvc.maju_back.chat.dto.ChatContextResponse;
import web.mvc.maju_back.chat.dto.RetrievalStatus;
import web.mvc.maju_back.chat.exception.ChatMessageNotFoundException;
import web.mvc.maju_back.chat.exception.ChatRoomNotFoundException;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatRoomRepository;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.persona.domain.PersonaStatus;

import java.util.List;

/**
 * M-01 대화 문맥 구성을 담당합니다. 채팅 팀원의 서비스가 같은 서버 안에서 buildContext를 직접 호출합니다.
 * 현재는 소유·질문 메시지 검증과 최근 대화까지 구성하며, 벡터 검색은 아직 연결되지 않았습니다.
 */
@Service
@Validated
@RequiredArgsConstructor
public class ChatContextService {

    private static final String USER_SENDER_TYPE = "USER";
    private static final String PERSONA_SENDER_TYPE = "PERSONA";
    // 최근 대화에 넣을 발신자. SYSTEM은 제외합니다(2026-12-14 결정).
    private static final List<String> RECENT_SENDER_TYPES = List.of(USER_SENDER_TYPE, PERSONA_SENDER_TYPE);
    // 시작값입니다. 묶음 크기 20개의 두 배로, 아직 임베딩되지 않은 구간을 덮습니다.
    private static final int RECENT_MESSAGE_LIMIT = 40;
    // 관련 묶음이 없을 때의 참고 텍스트입니다. 팀원이 null 확인 없이 프롬프트에 붙일 수 있게 빈 문자열을 씁니다.
    private static final String EMPTY_CONTEXT_TEXT = "";

    private final ChatRoomRepository chatRoomRepository;
    private final ChatMessageRepository chatMessageRepository;

    /**
     * 소유를 확인하고 질문 이전의 최근 대화로 문맥을 만듭니다.
     * 벡터 검색(P-01·M-02)이 아직 없어 관련 묶음 없이 UNAVAILABLE로 응답합니다.
     * 요청 값은 @Valid로 검증되며, 어긋나면 ConstraintViolationException이 발생합니다.
     */
    @Transactional(readOnly = true)
    public ChatContextResponse buildContext(@NotNull @Positive Long roomId, @NotNull @Valid ChatContextRequest request) {
        Long memberId = Long.parseLong(request.requesterMemberId());
        Long beforeMessageId = Long.parseLong(request.beforeMessageId());

        ChatRoom chatRoom = validateAccess(roomId, memberId, beforeMessageId);
        List<ChatContextMessage> recentMessages = findRecentMessages(roomId, beforeMessageId);

        return ChatContextResponse.builder()
                .chatRoomId(String.valueOf(chatRoom.getId()))
                .personaId(String.valueOf(chatRoom.getPersona().getId()))
                .retrievalStatus(RetrievalStatus.UNAVAILABLE)
                .recentMessages(recentMessages)
                .relatedChunks(List.of())
                .contextText(EMPTY_CONTEXT_TEXT)
                .truncated(false)
                .build();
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

    /** 질문 이전의 최근 대화를 오래된 순서로 반환합니다. 선택 후보 반영은 select_feedback 엔티티가 생긴 뒤 추가합니다. */
    private List<ChatContextMessage> findRecentMessages(Long roomId, Long beforeMessageId) {
        List<ChatMessage> newestFirst = chatMessageRepository.findRecentMessages(
                roomId, beforeMessageId, RECENT_SENDER_TYPES, PageRequest.of(0, RECENT_MESSAGE_LIMIT));

        return newestFirst.reversed().stream()
                .map(ChatContextMessage::from)
                .toList();
    }
}
