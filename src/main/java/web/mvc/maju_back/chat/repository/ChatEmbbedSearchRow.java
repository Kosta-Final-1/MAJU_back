package web.mvc.maju_back.chat.repository;

/** M-01 벡터 검색 결과 한 줄입니다. score는 1 - 코사인 거리로, 1에 가까울수록 질문과 비슷합니다. */
public interface ChatEmbbedSearchRow {

    Integer getId();

    Long getStartMessageId();

    Long getEndMessageId();

    Double getScore();
}
