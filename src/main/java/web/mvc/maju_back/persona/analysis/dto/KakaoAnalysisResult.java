package web.mvc.maju_back.persona.analysis.dto;

import java.util.List;

public record KakaoAnalysisResult(
        List<String> personalityKeywords,   //성격 키워드 (예: 다정한)
        List<String> speechStyleKeywords,   //말투 키워드 (예: 반말)
        String speechStyleSummary,          //말투 요약
        List<String> frequentExpressions    //자주 쓰는 표현
) {
}
