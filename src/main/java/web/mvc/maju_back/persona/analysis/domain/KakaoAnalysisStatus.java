package web.mvc.maju_back.persona.analysis.domain;

public enum KakaoAnalysisStatus {

    PENDING,     //요청이 저장되고 실행을 기다리는 중
    PROCESSING,  //AI 분석 중
    COMPLETED,   //분석 끝, 결과 조회 가능
    FAILED,      //분석 실패
    APPLIED      //사용자가 결과를 반영함 (반영 API에서 사용)
}
