package web.mvc.maju_back.persona.dto;

public record PersonaCreateResponse(


) {
}

//예시 코드입니다

/**
 *
 * public record PersonaCreateResponse(
 *
 *     String name,
 *     String personality
 *
 * ) {
 *
 *  //정적 팩토리 메서드
 *  //관례적으로 of는 전달 인자가 1개일때 사용하고, from은 전달 인자가 객체나 여러개일때 사용합니다.
 *  public static PersonaCreateResponse from(Persona persona){
 *
 *      //Response 객체를 생성합니다
 *      return new PersonaCreatResponse(
 *          persona.getName(),
 *          persona.getPersonality
 *      );
 *  }
 * }
 */
