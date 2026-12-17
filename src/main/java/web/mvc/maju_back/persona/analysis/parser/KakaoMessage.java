package web.mvc.maju_back.persona.analysis.parser;

//카카오메시지 데이터 한 건을 담는 그릇
public record KakaoMessage(

        String speaker, //화자
        String content //카톡 내용
) {
}
