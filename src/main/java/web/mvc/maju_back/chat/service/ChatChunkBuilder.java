package web.mvc.maju_back.chat.service;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import web.mvc.maju_back.chat.dto.ChatChunk;
import web.mvc.maju_back.chat.dto.ChatChunkMessage;

/**
 * M-02: 완료된 대화를 턴 단위로 모아 임베딩할 묶음으로 자릅니다.
 * 묶음은 메시지 20개 기준, 턴 경계에서만 자르고, 서로 겹치지 않습니다(2026-12-14 결정).
 * DB나 외부 호출 없이 입력 목록만으로 결과가 정해집니다.
 */
@Component
public class ChatChunkBuilder {

    // 시작값입니다. 묶음 하나에 담을 최소 메시지 수이며, 턴을 자르지 않으므로 조금 넘을 수 있습니다.
    public static final int CHUNK_MESSAGE_SIZE = 20;
    private static final String USER_SENDER_TYPE = "USER";
    private static final String PERSONA_SENDER_TYPE = "PERSONA";
    private static final String SENDER_SEPARATOR = ": ";
    private static final String LINE_SEPARATOR = "\n";

    /**
     * 오래된 순서의 메시지를 턴 단위로 모아, 메시지가 20개 이상 쌓일 때마다 묶음 하나로 자릅니다.
     * 20개가 안 되는 끝부분과 PERSONA 응답이 아직 없는 마지막 턴은 묶지 않고 다음 실행으로 넘깁니다.
     * 입력은 USER·PERSONA 메시지만, 메시지 ID 오름차순이어야 합니다.
     */
    public List<ChatChunk> build(List<ChatChunkMessage> messagesOldestFirst) {
        return build(messagesOldestFirst, false);
    }

    /**
     * 뒤에 이미 저장된 묶음이 있는 빈 구간용입니다. 더 쌓일 메시지가 없으므로
     * 20개 단위로 자른 뒤 남는 끝부분도, 응답이 없는 마지막 질문까지 포함해 마지막 묶음으로 만듭니다.
     */
    public List<ChatChunk> buildClosed(List<ChatChunkMessage> messagesOldestFirst) {
        return build(messagesOldestFirst, true);
    }

    // 턴을 모아 20개 이상이면 자른다. closed면 남은 끝부분도 묶음으로 만든다.
    private List<ChatChunk> build(List<ChatChunkMessage> messagesOldestFirst, boolean closed) {
        validate(messagesOldestFirst);

        List<ChatChunk> chunks = new ArrayList<>();
        List<ChatChunkMessage> current = new ArrayList<>();
        for (List<ChatChunkMessage> turn : splitIntoTurns(messagesOldestFirst, closed)) {
            current.addAll(turn);
            if (current.size() >= CHUNK_MESSAGE_SIZE) {
                chunks.add(toChunk(current));
                current = new ArrayList<>();
            }
        }
        if (closed && !current.isEmpty()) {
            chunks.add(toChunk(current));
        }
        return chunks;
    }

    // 발신자는 USER·PERSONA만, 메시지 ID는 겹치지 않고 오름차순인지 확인한다. 범위 저장이 이 순서에 기대기 때문이다.
    private void validate(List<ChatChunkMessage> messages) {
        Long previousId = null;
        for (ChatChunkMessage message : messages) {
            if (!isUser(message) && !isPersona(message)) {
                throw new IllegalArgumentException("묶음에는 USER·PERSONA 메시지만 넣을 수 있습니다.");
            }
            if (previousId != null && message.messageId() <= previousId) {
                throw new IllegalArgumentException("메시지는 ID 오름차순이어야 합니다.");
            }
            previousId = message.messageId();
        }
    }

    // USER 메시지마다 새 턴을 시작한다. 마지막 턴은 PERSONA 응답이 붙었거나 closed인 경우에만 포함한다.
    private List<List<ChatChunkMessage>> splitIntoTurns(List<ChatChunkMessage> messages, boolean closed) {
        List<List<ChatChunkMessage>> turns = new ArrayList<>();
        List<ChatChunkMessage> current = new ArrayList<>();
        for (ChatChunkMessage message : messages) {
            if (isUser(message) && !current.isEmpty()) {
                turns.add(current);
                current = new ArrayList<>();
            }
            current.add(message);
        }
        if (!current.isEmpty() && (closed || current.stream().anyMatch(this::isPersona))) {
            turns.add(current);
        }
        return turns;
    }

    // 메시지 범위와 "발신자: 내용" 줄들로 묶음을 만든다.
    private ChatChunk toChunk(List<ChatChunkMessage> messages) {
        String text = messages.stream()
                .map(message -> message.senderType() + SENDER_SEPARATOR + message.content())
                .collect(Collectors.joining(LINE_SEPARATOR));
        return new ChatChunk(
                messages.getFirst().messageId(),
                messages.getLast().messageId(),
                messages.size(),
                text);
    }

    // USER가 보낸 메시지인지 확인한다.
    private boolean isUser(ChatChunkMessage message) {
        return USER_SENDER_TYPE.equals(message.senderType());
    }

    // PERSONA가 보낸 메시지인지 확인한다.
    private boolean isPersona(ChatChunkMessage message) {
        return PERSONA_SENDER_TYPE.equals(message.senderType());
    }
}
