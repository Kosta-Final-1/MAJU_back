package web.mvc.maju_back.persona.analysis.dto;

public record SpeakerResponse(
        String name, //화자 이름
        boolean suggested //화자가 사용자가 만든 페르소나와 같은 사람일 가능성이 높은지
        //화자 이름이 페르소나 이름과 같다면 true
) {
}
