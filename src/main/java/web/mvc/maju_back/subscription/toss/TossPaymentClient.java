package web.mvc.maju_back.subscription.toss;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import web.mvc.maju_back.subscription.toss.exception.TossDeclinedException;
import web.mvc.maju_back.subscription.toss.exception.TossResultUnknownException;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

//토스페이먼츠 API를 호출
//빌링키는 URL에 들어가므로, 원본 예외(메시지에 URL이 있음)를 밖으로 넘기거나 로그에 남기지 않음!!!!!!
@Component
public class TossPaymentClient {

    //static인 이유: TossPaymentClient를 만들때마다 항상 똑같은 값을 가지기 때문에
    //-> 즉 인스턴스마다 값을 따로 가질 이유가 없어서 static으로 선언함

    private static final String IDEMPOTENCY_KEY = "Idempotency-Key"; //토스에서 정해둔 헤더 이름
    //기존 결제가 이미 있을 수 있는 오류 코드(문자열 안에 DUPLICATE.. 문자열이 있는지만 확인하면 됨
    //Set은 해시로 바로 찾는 O(1)이기 때문에 Set 사용
    private static final Set<String> EXISTING_PAYMENT_CODES = Set.of("DUPLICATED_ORDER_ID", "ALREADY_CANCELED_PAYMENT");

    private final RestClient restClient;

    //생성자
    public TossPaymentClient(
            @Qualifier("tossRestClient") RestClient restClient, //TossClientConfig에서 만든 tossRestClient와 토스시크릿키를 넣어줌
            @Value("${app.toss.secret-key:}") String secretKey) {

        //받은 restClient를 그대로 사용하지 않음
        //헤더에 아이디를 시크릿키를 두고 토스에서 인증
        //mutate(): 기존 설정(연결 주소, 제한시간)은 그대로 두고 복사본을 만드는 메서드)
        this.restClient = restClient.mutate()
                .defaultHeaders(headers -> headers.setBasicAuth(secretKey, ""))
                .build();
    }

    //카드 등록창에서 받은 authKey로 빌링키를 발급함 authKey는 한 번만 쓸 수 있음!
    public TossBillingKeyResponse issueBillingKey(String authKey, String customerKey) {
        try {
            return restClient.post() //post 요청 시작
                    .uri("/v1/billing/authorizations/issue")
                    .contentType(MediaType.APPLICATION_JSON) //요청 본문이 json이라는걸 알림
                    //요청 본문을 만ㄷ름
                    .body(Map.of("authKey", authKey, "customerKey", customerKey))
                    .retrieve() //요청을 보냄
                    .body(TossBillingKeyResponse.class); //응답을 TossBillingKeyResponse로 만듦
        } catch (RuntimeException e) {
            throw toTossException(e);
        }
    }

    //자동결제 승인을 보내는 api. 주문번호를 중복 방지 키로 써서 같은 주문을 다시 보내도 한 번만 결제되게 함
    public TossPaymentResponse charge(
            String billingKey, String customerKey, long amount, String orderId, String orderName) {
        try {
            return restClient.post()
                    .uri("/v1/billing/{billingKey}", billingKey)
                    .header(IDEMPOTENCY_KEY, orderId) //헤더 + orderID -> 같은 orderId로 요청이 두번가면 토스내에서 '같은 요청'으로 처리하기 위함
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("customerKey", customerKey, "amount", amount,
                            "orderId", orderId, "orderName", orderName))
                    .retrieve()
                    .body(TossPaymentResponse.class);
        } catch (RuntimeException e) {
            throw toTossException(e);
        }
    }

    //전액 환불. 같은 중복 방지 키로 다시 보내면 한 번만 취소됨
    public TossPaymentResponse cancel(String paymentKey, String reason, String idempotencyKey) {
        try {
            return restClient.post()
                    .uri("/v1/payments/{paymentKey}/cancel", paymentKey)
                    .header(IDEMPOTENCY_KEY, idempotencyKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("cancelReason", reason))
                    .retrieve()
                    .body(TossPaymentResponse.class);
        } catch (RuntimeException e) {
            throw toTossException(e);
        }
    }

    //결과를 모르는 결제를 확정할 때 사용함
    public Optional<TossPaymentResponse> findByOrderId(String orderId) {
        try {
            return Optional.of(restClient.get() //get 요청으로 조회
                    .uri("/v1/payments/orders/{orderId}", orderId) //orderId에 대한 결제 요청이 있으면.. 그 결과를 Optional로 감싸서 돌려줌
                    .retrieve()
                    .body(TossPaymentResponse.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty(); //토스에서 404(결제없음)으로 돌려주면 실패처리하지 않고 -> 빈 값을 돌려주게 함(아직 결제된 적이 없다 라는 의미로 봄)
        } catch (RuntimeException e) {
            //조회 요청 자체가 거절된 것(예: 401/403)이지, 그 결제가 거절됐다는 뜻이 아님. TossDeclinedException으로 바꾸지 않음
            throw new TossResultUnknownException(e.getClass().getSimpleName());
        }
    }

    //거절(4xx, 실제 카드 거절)과 결과 모름(타임아웃, 5xx, 409·기존 결제 가능성 있는 코드)을 나눔
    private RuntimeException toTossException(RuntimeException e) {
        if (e instanceof HttpClientErrorException error && !(e instanceof HttpClientErrorException.Conflict)) {
            String code = error.getResponseBodyAs(TossErrorResponse.class).code();
            //토스가 응답으로 준 code라는 변수(문자열 하나)를, 그 Set 안에 똑같은 문자열이 있는지 통째로 비교함
            if (EXISTING_PAYMENT_CODES.contains(code)) {
                return new TossResultUnknownException(code);
            }
            return new TossDeclinedException(code);
        }
        return new TossResultUnknownException(e.getClass().getSimpleName());
    }
}
