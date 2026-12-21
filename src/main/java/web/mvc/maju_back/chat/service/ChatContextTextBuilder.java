package web.mvc.maju_back.chat.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import web.mvc.maju_back.chat.dto.ChatContextChunk;
import web.mvc.maju_back.chat.dto.ChatContextText;

/**
 * M-01: 검색된 묶음을 글자 수 예산 안에서 대화 LLM에 넘길 참고 텍스트로 만듭니다.
 * 관련도 높은 묶음부터 담고, 예산을 넘는 묶음은 빼며 truncated=true로 표시합니다.
 */
@Component
public class ChatContextTextBuilder {

    // 시작값입니다(2026-12-17 결정). 대화 LLM이 정해지면 문맥 한도에 맞춰 조정합니다.
    public static final int MAX_CONTEXT_TEXT_LENGTH = 6000;
    private static final String CHUNK_HEADER = "[과거 대화]\n";
    private static final String CHUNK_SEPARATOR = "\n\n";

    /**
     * 관련도 높은 순서의 묶음을 예산 안에서 고르고, 고른 묶음을 대화 순서(오래된 것 먼저)로 이어 붙입니다.
     * 가장 관련 높은 묶음 하나만으로 예산을 넘으면 그 묶음의 내용을 예산에 맞춰 자릅니다.
     */
    public ChatContextText build(List<ChatContextChunk> chunksByScore) {
        List<ChatContextChunk> included = new ArrayList<>();
        int usedLength = 0;
        boolean truncated = false;

        for (ChatContextChunk chunk : chunksByScore) {
            int separatorLength = included.isEmpty() ? 0 : CHUNK_SEPARATOR.length();
            int blockLength = separatorLength + CHUNK_HEADER.length() + chunk.content().length();
            if (usedLength + blockLength <= MAX_CONTEXT_TEXT_LENGTH) {
                included.add(chunk);
                usedLength += blockLength;
            } else if (included.isEmpty()) {
                included.add(withContent(chunk, cut(chunk.content(), MAX_CONTEXT_TEXT_LENGTH - CHUNK_HEADER.length())));
                usedLength = MAX_CONTEXT_TEXT_LENGTH;
                truncated = true;
            } else {
                truncated = true;
            }
        }

        String text = included.stream()
                .sorted(Comparator.comparingLong(chunk -> Long.parseLong(chunk.startMessageId())))
                .map(chunk -> CHUNK_HEADER + chunk.content())
                .collect(Collectors.joining(CHUNK_SEPARATOR));
        return new ChatContextText(included, text, truncated);
    }

    // 내용만 바꾼 묶음을 만든다.
    private ChatContextChunk withContent(ChatContextChunk chunk, String content) {
        return ChatContextChunk.builder()
                .chunkId(chunk.chunkId())
                .startMessageId(chunk.startMessageId())
                .endMessageId(chunk.endMessageId())
                .content(content)
                .score(chunk.score())
                .build();
    }

    // 최대 글자 수까지만 남긴다. 이모지처럼 두 칸을 쓰는 글자를 반으로 자르지 않는다.
    private String cut(String text, int maxLength) {
        if (text.length() <= maxLength) {
            return text;
        }
        int end = maxLength;
        if (Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(0, end);
    }
}
