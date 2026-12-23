package web.mvc.maju_back.subscription.domain.constant;

public enum SubscriptionStatus {
    PENDING, //구독 신청 + 첫 결제 결과가 확정되기 전
    PROCESSING, //카드 등록 + 첫 결제를 진행 중. 이 구독을 선점해 동시 요청을 막음
    ACTIVE, //구독 중
    PAST_DUE, //갱신 결제 재시도 중(연체). 혜택은 유지
    CANCEL_SCHEDULED, //해지 신청 + 이용기간 남음
    EXPIRED, //구독 만료
    FAILED //첫 결제 거절
}
