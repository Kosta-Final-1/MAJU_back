package web.mvc.maju_back.persona.dto;

// 카톡 분석을 거친 초안이면 분석 작업 번호를 보낸다. 없으면 null
public record PersonaPreviewRequest(Long analysisJobId) {
}
