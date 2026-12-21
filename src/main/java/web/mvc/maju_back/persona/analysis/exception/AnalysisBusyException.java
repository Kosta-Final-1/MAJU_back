package web.mvc.maju_back.persona.analysis.exception;

//분석 스레드 2개가 모두 작업 중이고 + 대기 큐에서도 20개가 꽉 찼을때
public class AnalysisBusyException extends RuntimeException {
}
