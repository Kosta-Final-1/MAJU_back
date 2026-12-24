package web.mvc.maju_back.chat.service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import web.mvc.maju_back.chat.domain.ChatMessage;
import web.mvc.maju_back.chat.dto.ChatChunkMessage;
import web.mvc.maju_back.chat.dto.ChatContextMessage;
import web.mvc.maju_back.chat.dto.ChatLastMessageResponse;
import web.mvc.maju_back.chat.repository.ChatMessageRepository;
import web.mvc.maju_back.chat.repository.ChatSelectedContentRow;

/**
 * M-01·M-02: 원본 메시지를 문맥·묶음용 값으로 바꾸면서, 선택된 피드백 후보가 있으면 content만 후보 내용으로 바꿉니다.
 * messageId·senderType은 원본을 유지합니다. 호출하는 쪽의 트랜잭션 안에서 씁니다.
 */
@Component
@RequiredArgsConstructor
public class ChatSelectedContentResolver {

    private final ChatMessageRepository chatMessageRepository;

    /** 메시지 순서를 유지한 채 문맥용 값으로 바꿉니다. is_current인 메시지가 없으면 추가 조회를 하지 않습니다. */
    public List<ChatContextMessage> resolve(List<ChatMessage> messages) {
        Map<Long, ChatSelectedContentRow> selected = findSelected(messages);

        return messages.stream()
                .map(message -> toContextMessage(message, selected))
                .toList();
    }

    /** 조회 응답용으로 바꿉니다. 선택된 후보가 있으면 content와 selectedCandidateId에 반영하고, 후보는 한 번에 일괄 조회합니다. */
    public List<ChatLastMessageResponse> toResponses(List<ChatMessage> messages) {
        Map<Long, ChatSelectedContentRow> selected = findSelected(messages);

        return messages.stream()
                .map(message -> ChatLastMessageResponse.from(message, selected.get(message.getId())))
                .toList();
    }

    /** is_current인 메시지의 선택 행을 메시지 번호별로 일괄 조회합니다. 없으면 조회하지 않습니다. */
    public Map<Long, ChatSelectedContentRow> findSelected(List<ChatMessage> messages) {
        List<Long> currentIds = messages.stream()
                .filter(ChatMessage::isCurrent)
                .map(ChatMessage::getId)
                .toList();
        if (currentIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return chatMessageRepository.findSelectedContents(currentIds).stream()
                .collect(Collectors.toMap(ChatSelectedContentRow::getMessageId, Function.identity()));
    }

    /** M-02 묶음용 값으로 바꿉니다. 검색 결과 원문과 같은 내용이 벡터에 들어가도록 선택된 후보 내용을 씁니다. */
    public List<ChatChunkMessage> resolveForChunks(List<ChatMessage> messages) {
        return resolve(messages).stream()
                .map(message -> new ChatChunkMessage(
                        Long.valueOf(message.messageId()), message.senderType(), message.content()))
                .toList();
    }

    // 선택된 후보가 있으면 내용만 바꾸고, 없으면 원본 그대로 바꾼다.
    private ChatContextMessage toContextMessage(ChatMessage message, Map<Long, ChatSelectedContentRow> selected) {
        ChatSelectedContentRow row = selected.get(message.getId());
        if (row == null) {
            return ChatContextMessage.from(message);
        }
        return new ChatContextMessage(
                String.valueOf(message.getId()), message.getSenderType(), row.getContent(), message.getCreatedAt());
    }
}
