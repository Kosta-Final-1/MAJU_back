package web.mvc.maju_back.chat.dto;

/** AI가 만든 저장 전 후보 한 개입니다. reason은 현재 답변과 무엇이 달라졌는지 적은 설명입니다. */
public record ChatCandidateDraft(String content, String reason) {
}
