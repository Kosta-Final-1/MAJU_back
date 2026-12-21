package web.mvc.maju_back.persona.ai;

import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResult;

//예시 채팅 생성 담당
public interface PersonaPreviewClient {

    //analysis는 카톡 분석을 거치지 않았으면 null, feedback은 피드백이 없으면 null
    PersonaPreviewResult generate(PersonaDraftResponse draft, KakaoAnalysisResult analysis, String feedback);
}
