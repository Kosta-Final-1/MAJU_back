package web.mvc.maju_back.persona.analysis.ai;

import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.parser.KakaoMessage;

import java.util.List;

//말투 분석 담당
public interface KakaoAnalysisClient {

    KakaoAnalysisResult analyze(String speakerName, List<KakaoMessage> messages);
}
