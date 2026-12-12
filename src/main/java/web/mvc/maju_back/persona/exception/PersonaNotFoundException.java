package web.mvc.maju_back.persona.exception;

/**
 * 페르소나를 찾지 못했을 때 404로 응답하기 위한 예외
 * 남의 페르소나를 요청해도 똑같이 "없음"으로 답한다
 */
public class PersonaNotFoundException extends RuntimeException {

}
