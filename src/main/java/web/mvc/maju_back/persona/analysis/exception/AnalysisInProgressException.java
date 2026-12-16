package web.mvc.maju_back.persona.analysis.exception;

//같은 페르소나에 PENDING이나 PROCESSING 작업이 이미 있을때 -> 즉, 이미 카톡 분석 작업하고 있을때 예외
public class AnalysisInProgressException extends RuntimeException {
}
