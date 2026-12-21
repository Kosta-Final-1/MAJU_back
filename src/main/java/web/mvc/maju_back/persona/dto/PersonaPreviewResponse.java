package web.mvc.maju_back.persona.dto;

import java.util.List;

public record PersonaPreviewResponse(
        List<String> messages,             //예시 채팅 (예: "지우야 밥은 먹었어?")
        List<String> personalityKeywords,  //성격(예: 다정한)
        List<String> speechStyleKeywords   //말투(예: 반말)
) {
}
