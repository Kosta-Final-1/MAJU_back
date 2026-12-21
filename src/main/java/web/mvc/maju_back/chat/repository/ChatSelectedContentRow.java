package web.mvc.maju_back.chat.repository;

/** 원본 메시지에 현재 선택된 피드백 후보의 내용입니다. */
public interface ChatSelectedContentRow {

    Long getMessageId();

    /** 선택된 후보의 번호입니다. */
    Long getCandidateId();

    String getContent();
}
