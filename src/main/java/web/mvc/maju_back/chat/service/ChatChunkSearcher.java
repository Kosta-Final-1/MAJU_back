package web.mvc.maju_back.chat.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.domain.ChatPromptTime;
import web.mvc.maju_back.chat.dto.ChatContextChunk;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.repository.ChatEmbbedRepository;
import web.mvc.maju_back.chat.repository.ChatEmbbedSearchRow;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;

/**
 * M-01: 질문 벡터로 비슷한 대화 묶음을 찾고, 묶음 범위의 원문을 다시 읽어 문맥용 묶음으로 만듭니다.
 * 검색과 원문 읽기를 짧은 읽기 전용 트랜잭션 하나로 처리합니다. 질문 임베딩은 이 트랜잭션 밖에서 합니다.
 */
@Service
@RequiredArgsConstructor
public class ChatChunkSearcher {

    // 검색된 묶음 앞뒤로 더 붙일 메시지 수입니다(2026-12-17 결정). 끊긴 대화의 맥락을 보완합니다.
    static final int NEIGHBOR_MESSAGE_COUNT = 2;
    // 최근 대화·다른 묶음과 겹쳐 빠지는 묶음이 있어도 topK를 채우도록 더 찾아 둘 개수입니다.
    static final int SEARCH_MARGIN = 2;
    private static final String SENDER_SEPARATOR = ": ";
    private static final String LINE_SEPARATOR = "\n";

    private final ChatEmbbedRepository chatEmbbedRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ChatSelectedContentResolver chatSelectedContentResolver;

    /**
     * 현재 질문 이전의 묶음 중 질문과 비슷한 순서로 최대 topK개를 문맥용 묶음으로 돌려줍니다.
     * excludedMessageIds(최근 대화)나 앞선 묶음에 이미 들어간 메시지는 다시 넣지 않고,
     * 묶음 범위의 메시지가 모두 겹치면 그 묶음을 뺍니다. 결과는 관련도 높은 순서입니다.
     */
    @Transactional(readOnly = true)
    public List<ChatContextChunk> search(
            Long roomId, Long beforeMessageId, float[] queryVector, int topK, Set<String> excludedMessageIds) {
        List<ChatEmbbedSearchRow> rows = chatEmbbedRepository.searchNearest(
                roomId, beforeMessageId, toVectorLiteral(queryVector), topK + SEARCH_MARGIN);

        Set<String> usedMessageIds = new HashSet<>(excludedMessageIds);
        List<ChatContextChunk> chunks = new ArrayList<>();
        for (ChatEmbbedSearchRow row : rows) {
            if (chunks.size() == topK) {
                break;
            }
            ChatContextChunk chunk = toChunk(roomId, beforeMessageId, row, usedMessageIds);
            if (chunk != null) {
                chunks.add(chunk);
            }
        }
        return chunks;
    }

    // 묶음 범위와 앞뒤 메시지를 읽어 아직 쓰지 않은 메시지로 내용을 만든다. 범위 안에 새 메시지가 없으면 null이다.
    private ChatContextChunk toChunk(Long roomId, Long beforeMessageId, ChatEmbbedSearchRow row, Set<String> usedMessageIds) {
        List<ChatContextMessage> core = chatSelectedContentResolver.resolve(chatMessageRepository.findMessagesInRange(
                roomId, row.getStartMessageId(), row.getEndMessageId(), ChatContextReader.RECENT_SENDER_TYPES));
        List<ChatContextMessage> newCore = core.stream()
                .filter(message -> !usedMessageIds.contains(message.messageId()))
                .toList();
        if (newCore.isEmpty()) {
            return null;
        }

        List<ChatContextMessage> messages = new ArrayList<>();
        messages.addAll(previousNeighbors(roomId, row.getStartMessageId()));
        messages.addAll(core);
        messages.addAll(nextNeighbors(roomId, row.getEndMessageId(), beforeMessageId));
        List<ChatContextMessage> unused = messages.stream()
                .filter(message -> !usedMessageIds.contains(message.messageId()))
                .toList();
        unused.forEach(message -> usedMessageIds.add(message.messageId()));

        return ChatContextChunk.builder()
                .chunkId(String.valueOf(row.getId()))
                .startMessageId(String.valueOf(row.getStartMessageId()))
                .endMessageId(String.valueOf(row.getEndMessageId()))
                .content(toContent(unused))
                .score(row.getScore())
                .build();
    }

    // 묶음 시작 직전 메시지를 최대 2개, 오래된 순서로 읽는다.
    private List<ChatContextMessage> previousNeighbors(Long roomId, Long startMessageId) {
        List<ChatMessage> newestFirst = chatMessageRepository.findRecentMessages(
                roomId, startMessageId, ChatContextReader.RECENT_SENDER_TYPES,
                PageRequest.of(0, NEIGHBOR_MESSAGE_COUNT));
        return chatSelectedContentResolver.resolve(newestFirst.reversed());
    }

    // 묶음 끝 바로 뒤 메시지를 최대 2개 읽는다. 현재 질문과 그 이후 메시지는 넣지 않는다.
    private List<ChatContextMessage> nextNeighbors(Long roomId, Long endMessageId, Long beforeMessageId) {
        List<ChatMessage> next = chatMessageRepository.findChunkCandidates(
                        roomId, endMessageId, ChatContextReader.RECENT_SENDER_TYPES,
                        PageRequest.of(0, NEIGHBOR_MESSAGE_COUNT))
                .stream()
                .filter(message -> message.getId() < beforeMessageId)
                .toList();
        return chatSelectedContentResolver.resolve(next);
    }

    // "발신자: 내용" 줄을 이어 붙이고, 날짜가 바뀔 때마다 "[날짜]" 줄을 넣는다.
    // 날짜 줄은 LLM에 넘기는 글에만 있고 M-02 임베딩 텍스트에는 없다.
    private String toContent(List<ChatContextMessage> messages) {
        List<String> lines = new ArrayList<>();
        String previousDate = null;
        for (ChatContextMessage message : messages) {
            String date = message.createdAt() == null ? null : ChatPromptTime.formatDate(message.createdAt());
            if (date != null && !date.equals(previousDate)) {
                lines.add("[" + date + "]");
                previousDate = date;
            }
            lines.add(message.senderType() + SENDER_SEPARATOR + message.content());
        }
        return String.join(LINE_SEPARATOR, lines);
    }

    // pgvector가 읽을 수 있는 "[0.1,0.2,...]" 문자열로 바꾼다.
    static String toVectorLiteral(float[] vector) {
        StringBuilder literal = new StringBuilder(vector.length * 12).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                literal.append(',');
            }
            literal.append(vector[i]);
        }
        return literal.append(']').toString();
    }
}
