package web.mvc.maju_back.subscription.service;

//201로 응답할지 202로 응답할지 컨트롤러에 알려준다. 거절은 예외로 처리한다
public enum SubscriptionCreateOutcome {
    CREATED, //생성됐다
    PENDING_CONFIRMATION //요청은 받았는데 확정 못했다
}
