package web.mvc.maju_back.chat.client;

/** P-01 임베딩 입력 종류: 저장할 대화 묶음(DOCUMENT) 또는 검색 질문(QUERY) */
public enum EmbeddingInputType {
    // 대화 묶음. 한 번에 1~32개
    DOCUMENT,
    // 검색 질문. 한 번에 1개
    QUERY
}
