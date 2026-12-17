package web.mvc.maju_back.chat.service;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import web.mvc.maju_back.chat.client.EmbeddingClient;
import web.mvc.maju_back.chat.dto.ChatContextChunk;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatContextRequest;
import web.mvc.maju_back.chat.dto.ChatContextResponse;
import web.mvc.maju_back.chat.dto.ChatContextSnapshot;
import web.mvc.maju_back.chat.dto.ChatContextText;
import web.mvc.maju_back.chat.dto.RetrievalStatus;
import web.mvc.maju_back.chat.exception.EmbeddingFailedException;

/**
 * M-01 대화 문맥 구성을 담당합니다. 채팅 팀원의 서비스가 같은 서버 안에서 buildContext를 직접 호출합니다.
 * DB 읽기는 ChatContextReader·ChatChunkSearcher의 짧은 트랜잭션에서만 하고,
 * 이 클래스는 트랜잭션 없이 순서만 정합니다. 질문 임베딩은 두 트랜잭션 사이, DB 연결 없이 호출합니다.
 */
@Slf4j
@Service
@Validated
@RequiredArgsConstructor
public class ChatContextService {

    // 관련 묶음이 없을 때의 참고 텍스트입니다. 팀원이 null 확인 없이 프롬프트에 붙일 수 있게 빈 문자열을 씁니다.
    private static final String EMPTY_CONTEXT_TEXT = "";

    private final ChatContextReader chatContextReader;
    private final EmbeddingClient embeddingClient;
    private final ChatChunkSearcher chatChunkSearcher;
    private final ChatContextTextBuilder chatContextTextBuilder;

    /**
     * 소유를 확인하고 최근 대화와 질문 관련 과거 대화 묶음으로 문맥을 만듭니다.
     * 임베딩 서버 장애면 최근 대화만 담아 UNAVAILABLE로, 관련 묶음이 없으면 NO_MATCH로 응답합니다.
     * 요청 값은 @Valid로 검증되며, 어긋나면 ConstraintViolationException이 발생합니다.
     */
    public ChatContextResponse buildContext(@NotNull @Positive Long roomId, @NotNull @Valid ChatContextRequest request) {
        Long memberId = Long.parseLong(request.requesterMemberId());
        Long beforeMessageId = Long.parseLong(request.beforeMessageId());

        ChatContextSnapshot snapshot = chatContextReader.read(roomId, memberId, beforeMessageId);

        float[] queryVector;
        try {
            queryVector = embeddingClient.embedQuery(request.queryText());
        } catch (EmbeddingFailedException e) {
            log.warn("질문 임베딩 실패로 최근 대화만 반환 roomId={}, retryable={}", roomId, e.isRetryable(), e);
            return response(snapshot, RetrievalStatus.UNAVAILABLE, List.of(), EMPTY_CONTEXT_TEXT, false);
        }

        List<ChatContextChunk> found = chatChunkSearcher.search(
                roomId, beforeMessageId, queryVector, request.topK(), recentMessageIds(snapshot));
        if (found.isEmpty()) {
            return response(snapshot, RetrievalStatus.NO_MATCH, List.of(), EMPTY_CONTEXT_TEXT, false);
        }

        ChatContextText contextText = chatContextTextBuilder.build(found);
        return response(snapshot, RetrievalStatus.SUCCESS,
                contextText.includedChunks(), contextText.text(), contextText.truncated());
    }

    // 최근 대화에 이미 들어간 메시지 번호. 검색 결과에서 같은 메시지를 다시 넣지 않기 위해 쓴다.
    private Set<String> recentMessageIds(ChatContextSnapshot snapshot) {
        return snapshot.recentMessages().stream()
                .map(ChatContextMessage::messageId)
                .collect(Collectors.toSet());
    }

    // 응답 본문을 만든다.
    private ChatContextResponse response(ChatContextSnapshot snapshot, RetrievalStatus status,
                                         List<ChatContextChunk> chunks, String contextText, boolean truncated) {
        return ChatContextResponse.builder()
                .chatRoomId(snapshot.chatRoomId())
                .personaId(snapshot.personaId())
                .retrievalStatus(status)
                .recentMessages(snapshot.recentMessages())
                .relatedChunks(chunks)
                .contextText(contextText)
                .truncated(truncated)
                .build();
    }
}
