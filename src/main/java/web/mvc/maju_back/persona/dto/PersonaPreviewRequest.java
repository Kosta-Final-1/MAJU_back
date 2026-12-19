package web.mvc.maju_back.persona.dto;

import jakarta.validation.constraints.Max;
import org.hibernate.validator.constraints.CodePointLength;

// 카톡 분석을 거친 초안이면 분석 작업 번호를 보낸다. 없으면 null
public record PersonaPreviewRequest(

        //카톡을 첨부하지 않은 사용자가 있을 수 있으므로 null을 허용한다
        Long analysisJobId,

        //예시 채팅을 보고 남긴 피드백. 처음 만들 때는 null
        @Max(1000)
        String feedback

) {
}
