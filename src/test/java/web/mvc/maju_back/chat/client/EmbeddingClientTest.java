package web.mvc.maju_back.chat.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.SocketTimeoutException;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import web.mvc.maju_back.chat.exception.EmbeddingFailedException;

/** 가짜 embedding-server로 EmbeddingClient의 요청 형식과 응답 검증을 확인하는 테스트 */
class EmbeddingClientTest {

    private static final String BASE_URL = "http://embedding.test";
    private static final String URL = BASE_URL + "/api/internal/v1/embeddings";
    private static final int DIMENSIONS = 3;
    private static final String MODEL_VERSION = "bge-m3-1024-v1";

    private MockRestServiceServer server;
    private EmbeddingClient client;

    /** 테스트마다 가짜 서버에 연결된 RestClient로 클라이언트를 새로 만든다. */
    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new EmbeddingClient(builder.build(), DIMENSIONS, MODEL_VERSION);
    }

    /** 질문은 QUERY 1개로 보내고, 받은 벡터를 그대로 돌려준다. */
    @Test
    void embedQuerySendsQueryAndReturnsVector() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.contractVersion").value(1))
                .andExpect(jsonPath("$.inputType").value("QUERY"))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].text").value("바다 기억나?"))
                .andRespond(withSuccess(
                        response(MODEL_VERSION, DIMENSIONS, item("query", "[0.1,0.2,0.3]")),
                        MediaType.APPLICATION_JSON));

        float[] vector = client.embedQuery("바다 기억나?");

        assertArrayEquals(new float[] {0.1f, 0.2f, 0.3f}, vector);
        server.verify();
    }

    /** 대화 묶음은 DOCUMENT로 보내고, 요청 순서대로 벡터를 돌려준다. */
    @Test
    void embedDocumentsReturnsVectorsInRequestOrder() {
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.inputType").value("DOCUMENT"))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andRespond(withSuccess(
                        response(MODEL_VERSION, DIMENSIONS,
                                item("chunk-a", "[0.1,0.1,0.1]"), item("chunk-b", "[0.2,0.2,0.2]")),
                        MediaType.APPLICATION_JSON));

        List<EmbeddingVector> vectors = client.embedDocuments(List.of(
                new EmbeddingInput("chunk-a", "USER: 안녕"), new EmbeddingInput("chunk-b", "USER: 잘 자")));

        assertEquals(List.of("chunk-a", "chunk-b"), vectors.stream().map(EmbeddingVector::inputId).toList());
        assertEquals(0.2f, vectors.get(1).embedding()[0]);
        server.verify();
    }

    /** 계약과 다른 응답은 저장·검색에 쓰지 않도록 재시도 불가 실패로 거부한다. */
    @ParameterizedTest
    @MethodSource("invalidResponses")
    void rejectsInvalidResponse(String responseJson) {
        server.expect(requestTo(URL)).andRespond(withSuccess(responseJson, MediaType.APPLICATION_JSON));

        EmbeddingFailedException exception =
                assertThrows(EmbeddingFailedException.class, () -> client.embedQuery("질문"));

        assertFalse(exception.isRetryable());
    }

    /** 서버 오류는 500번대만 재시도 가능으로 표시한다. */
    @ParameterizedTest
    @CsvSource({"502, true", "504, true", "422, false", "400, false"})
    void mapsErrorStatusToRetryable(int status, boolean retryable) {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.valueOf(status)));

        EmbeddingFailedException exception =
                assertThrows(EmbeddingFailedException.class, () -> client.embedQuery("질문"));

        assertEquals(retryable, exception.isRetryable());
    }

    /** 시간 초과·연결 실패는 재시도 가능한 실패로 바꾼다. */
    @Test
    void treatsTimeoutAsRetryable() {
        server.expect(requestTo(URL)).andRespond(request -> {
            throw new SocketTimeoutException("timeout");
        });

        EmbeddingFailedException exception =
                assertThrows(EmbeddingFailedException.class, () -> client.embedQuery("질문"));

        assertTrue(exception.isRetryable());
    }

    /** 대화 묶음이 0개이거나 33개 이상이면 서버를 부르지 않고 거부한다. */
    @ParameterizedTest
    @MethodSource("outOfRangeBatches")
    void rejectsDocumentBatchOutOfRange(List<EmbeddingInput> inputs) {
        assertThrows(IllegalArgumentException.class, () -> client.embedDocuments(inputs));

        server.verify();
    }

    // 모델·차원·개수·inputId·벡터 길이·계약 버전이 하나씩 틀린 응답들
    private static Stream<String> invalidResponses() {
        return Stream.of(
                response("other-model-v1", DIMENSIONS, item("query", "[0.1,0.2,0.3]")),
                response(MODEL_VERSION, 1024, item("query", "[0.1,0.2,0.3]")),
                response(MODEL_VERSION, DIMENSIONS),
                response(MODEL_VERSION, DIMENSIONS, item("other-id", "[0.1,0.2,0.3]")),
                response(MODEL_VERSION, DIMENSIONS, item("query", "[0.1,0.2]")),
                "{\"contractVersion\":2,\"requestId\":\"r\",\"modelVersion\":\"" + MODEL_VERSION
                        + "\",\"dimensions\":3,\"items\":[" + item("query", "[0.1,0.2,0.3]") + "]}");
    }

    // 허용 범위(1~32) 밖의 묶음 목록들
    private static Stream<List<EmbeddingInput>> outOfRangeBatches() {
        List<EmbeddingInput> tooMany = IntStream.range(0, EmbeddingClient.MAX_DOCUMENT_BATCH_SIZE + 1)
                .mapToObj(number -> new EmbeddingInput("chunk-" + number, "text"))
                .toList();
        return Stream.of(List.of(), tooMany);
    }

    // 정상 형식의 응답 JSON을 만든다.
    private static String response(String modelVersion, int dimensions, String... items) {
        return "{\"contractVersion\":1,\"requestId\":\"r\",\"modelVersion\":\"" + modelVersion
                + "\",\"dimensions\":" + dimensions + ",\"items\":[" + String.join(",", items) + "]}";
    }

    // 응답 items의 한 줄 JSON을 만든다.
    private static String item(String inputId, String embeddingJson) {
        return "{\"inputId\":\"" + inputId + "\",\"embedding\":" + embeddingJson + "}";
    }
}
