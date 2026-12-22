package web.mvc.maju_back.subscription.toss;

//빌링키 발급 응답
public record TossBillingKeyResponse(String billingKey, String customerKey) {

    //로그에 빌링키가 남으면 안됨! customerKey(사용자를 식별하기 위한 고유값)만 기록
    @Override
    public String toString() {
        return "TossBillingKeyResponse[customerKey=" + customerKey + "]";
    }
}
