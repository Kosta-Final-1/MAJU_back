package web.mvc.maju_back.chat.dto;

import java.util.List;

/** 후보 생성 AI의 응답 형식입니다. */
public record ChatCandidateResult(List<ChatCandidateDraft> candidates) {
}
