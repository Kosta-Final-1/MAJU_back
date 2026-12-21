package web.mvc.maju_back.persona.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

//AI가 준 설정과 예시 채팅. 설정을 먼저 정하고 채팅을 쓰도록 messages를 맨 뒤에 둔다
@JsonPropertyOrder({"personalityKeywords", "speechStyleKeywords", "userCallName", "backgroundToAdd",
        "messages"})
public record PersonaPreviewResult(
        List<String> personalityKeywords,
        List<String> speechStyleKeywords,
        String userCallName,      //바꿀 호칭. 없으면 빈 글자
        String backgroundToAdd,   //배경에 추가할 한 줄. 없으면 빈 글자
        List<String> messages
) {
}
