package web.mvc.maju_back.chat.service;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import web.mvc.maju_back.chat.dto.ChatContextRequest;
import web.mvc.maju_back.chat.dto.ChatContextResponse;
import web.mvc.maju_back.chat.dto.ChatContextSnapshot;
import web.mvc.maju_back.chat.dto.RetrievalStatus;

/**
 * M-01 대화 문맥 구성을 담당합니다. 채팅 팀원의 서비스가 같은 서버 안에서 buildContext를 직접 호출합니다.
 * DB 읽기는 ChatContextReader의 짧은 트랜잭션에서만 하고, 이 클래스는 트랜잭션 없이 순서만 정합니다.
 * 현재는 소유·질문 메시지 검증과 최근 대화까지 구성하며, 벡터 검색은 아직 연결되지 않았습니다.
 */
@Service
@Validated
@RequiredArgsConstructor
public class ChatContextService {

    // 관련 묶음이 없을 때의 참고 텍스트입니다. 팀원이 null 확인 없이 프롬프트에 붙일 수 있게 빈 문자열을 씁니다.
    private static final String EMPTY_CONTEXT_TEXT = "";

    private final ChatContextReader chatContextReader;

    /**
     * 소유를 확인하고 질문 이전의 최근 대화로 문맥을 만듭니다.
     * 벡터 검색이 아직 없어 관련 묶음 없이 UNAVAILABLE로 응답합니다.
     * 요청 값은 @Valid로 검증되며, 어긋나면 ConstraintViolationException이 발생합니다.
     * 다음 단계에서 임베딩 서버 호출이 이 메서드에 들어오므로 여기에는 트랜잭션을 걸지 않습니다.
     */
    public ChatContextResponse buildContext(@NotNull @Positive Long roomId, @NotNull @Valid ChatContextRequest request) {
        Long memberId = Long.parseLong(request.requesterMemberId());
        Long beforeMessageId = Long.parseLong(request.beforeMessageId());

        ChatContextSnapshot snapshot = chatContextReader.read(roomId, memberId, beforeMessageId);

        return ChatContextResponse.builder()
                .chatRoomId(snapshot.chatRoomId())
                .personaId(snapshot.personaId())
                .retrievalStatus(RetrievalStatus.UNAVAILABLE)
                .recentMessages(snapshot.recentMessages())
                .relatedChunks(List.of())
                .contextText(EMPTY_CONTEXT_TEXT)
                .truncated(false)
                .build();
    }
}
