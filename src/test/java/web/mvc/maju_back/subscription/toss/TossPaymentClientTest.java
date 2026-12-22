package web.mvc.maju_back.subscription.toss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import web.mvc.maju_back.subscription.toss.exception.TossDeclinedException;
import web.mvc.maju_back.subscription.toss.exception.TossResultUnknownException;

//가짜 토스 서버로 요청 형식과 거절·결과 모름의 구분을 확인하는 테스트
class TossPaymentClientTest {

    private static final String BASE_URL = "http://toss.test";
    private static final String CHARGE_URL = BASE_URL + "/v1/billing/billing-key";

    private MockRestServiceServer server;
    private TossPaymentClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new TossPaymentClient(builder.build(), "test_sk");
    }

    @Test
    void issueBillingKeyReturnsBillingKey() {
        server.expect(requestTo(BASE_URL + "/v1/billing/authorizations/issue"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("""
                        {"billingKey":"billing-key","customerKey":"customer-1","card":{"number":"43301234****123*"}}
                        """, MediaType.APPLICATION_JSON));

        TossBillingKeyResponse response = client.issueBillingKey("auth-key", "customer-1");

        assertEquals("billing-key", response.billingKey());
        assertFalse(response.toString().contains("billing-key"));
    }

    @Test
    void chargeSendsAuthorizationAndIdempotencyKey() {
        String basic = "Basic " + Base64.getEncoder().encodeToString("test_sk:".getBytes(StandardCharsets.UTF_8));
        server.expect(requestTo(CHARGE_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", basic))
                .andExpect(header("Idempotency-Key", "order-1"))
                .andRespond(withSuccess("""
                        {"paymentKey":"pay-1","orderId":"order-1","status":"DONE","totalAmount":9900,
                         "approvedAt":"2027-01-21T10:00:00+09:00","method":"카드"}
                        """, MediaType.APPLICATION_JSON));

        TossPaymentResponse response = charge();

        assertEquals("DONE", response.status());
        assertEquals("pay-1", response.paymentKey());
        server.verify();
    }

    @Test
    void clientErrorIsDeclined() {
        server.expect(requestTo(CHARGE_URL))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"REJECT_CARD_PAYMENT\",\"message\":\"한도 초과\"}"));

        TossDeclinedException exception = assertThrows(TossDeclinedException.class, this::charge);

        assertEquals("REJECT_CARD_PAYMENT", exception.getCode());
    }

    @ParameterizedTest
    @ValueSource(ints = {409, 500, 503})
    void conflictAndServerErrorAreUnknown(int status) {
        server.expect(requestTo(CHARGE_URL)).andRespond(withStatus(HttpStatus.valueOf(status)));

        assertThrows(TossResultUnknownException.class, this::charge);
    }

    //시간 초과는 결과 모름이고, 예외에 빌링키(URL)가 남지 않는다.
    @Test
    void timeoutIsUnknownWithoutBillingKey() {
        server.expect(requestTo(CHARGE_URL)).andRespond(request -> {
            throw new SocketTimeoutException("timeout");
        });

        TossResultUnknownException exception = assertThrows(TossResultUnknownException.class, this::charge);

        assertFalse(exception.getMessage().contains("billing-key"));
        assertNull(exception.getCause());
    }

    @Test
    void missingPaymentIsEmpty() {
        server.expect(requestTo(BASE_URL + "/v1/payments/orders/order-1"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"NOT_FOUND_PAYMENT\",\"message\":\"없음\"}"));

        assertTrue(client.findByOrderId("order-1").isEmpty());
    }

    private TossPaymentResponse charge() {
        return client.charge("billing-key", "customer-1", 9900, "order-1", "월간구독");
    }
}
