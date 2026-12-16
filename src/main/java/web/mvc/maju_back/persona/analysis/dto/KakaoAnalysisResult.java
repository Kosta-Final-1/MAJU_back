package web.mvc.maju_back.persona.analysis.dto;

import java.util.List;

public record KakaoAnalysisResult(

        String speechStyleSummary,  //말투 요약
        List<String> frequentExpressions  //자주 쓰는 표현
) {
}
