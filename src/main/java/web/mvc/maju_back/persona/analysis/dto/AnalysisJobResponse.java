package web.mvc.maju_back.persona.analysis.dto;

import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisStatus;

public record AnalysisJobResponse(
        Long jobId,
        KakaoAnalysisStatus status
) {
}
