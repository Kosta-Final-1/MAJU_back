package web.mvc.maju_back.persona.analysis.dto;

import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisStatus;

public record AnalysisJobResultResponse(

        Long jobId,
        KakaoAnalysisStatus status,
        KakaoAnalysisResult result,   //COMPLETED일 때만 값이 있음
        String errorCode              //FAILED일 때만 값이 있음
) {
    public static AnalysisJobResultResponse from(KakaoAnalysisJob job) {
        return new AnalysisJobResultResponse(
                job.getId(), job.getStatus(), job.getResultJson(), job.getErrorCode());
    }
}
