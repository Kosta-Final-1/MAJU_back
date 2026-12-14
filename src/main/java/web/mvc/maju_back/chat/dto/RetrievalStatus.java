package web.mvc.maju_back.chat.dto;

/** M-01에서 관련 대화 벡터 검색이 어떻게 끝났는지 나타냅니다. */
public enum RetrievalStatus {
    /** 관련 묶음을 하나 이상 찾음 */
    SUCCESS,
    /** 검색은 성공했지만 관련 묶음이 없음 */
    NO_MATCH,
    /** 임베딩 장애로 검색하지 못해 최근 대화만 반환 */
    UNAVAILABLE
}