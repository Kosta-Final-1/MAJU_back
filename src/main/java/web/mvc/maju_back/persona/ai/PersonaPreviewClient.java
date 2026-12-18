package web.mvc.maju_back.persona.ai;

import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaPreviewResult;

//예시 채팅 생성 담당. 테스트에서는 가짜로 바꿔 끼운다
public interface PersonaPreviewClient {

    //analysis는 카톡 분석을 거치지 않았으면 null
    PersonaPreviewResult generate(PersonaDraftResponse draft, KakaoAnalysisResult analysis);
}
