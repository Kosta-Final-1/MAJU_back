package web.mvc.maju_back.notification.service;

public record PersonaTone(
        Long personaId, String name, String userCallName, String relationship,
        String personality, String speechStyle,
        String analysisSummary, String analysisExpressions
) {

}
