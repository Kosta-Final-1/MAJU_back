package web.mvc.maju_back.chat.client;

import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import web.mvc.maju_back.chat.exception.EmbeddingFailedException;

/** Python 임베딩 서버(P-01)를 호출해 텍스트를 벡터로 바꾸고, 응답이 계약에 맞는지 검증합니다. */
@Slf4j
@Component
public class EmbeddingClient {

    public static final int MAX_DOCUMENT_BATCH_SIZE = 32;
    private static final String EMBEDDINGS_PATH = "/api/internal/v1/embeddings";
    private static final String QUERY_INPUT_ID = "query";

    private final RestClient restClient;
    private final int expectedDimensions;
    private final String expectedModelVersion;

    /** embedding-server 전용 RestClient와 기대하는 모델 설정을 받습니다. */
    public EmbeddingClient(
            @Qualifier("embeddingRestClient") RestClient restClient,
            @Value("${app.embedding.dimensions:1024}") int expectedDimensions,
            @Value("${app.embedding.model-version:bge-m3-1024-v1}") String expectedModelVersion) {
        this.restClient = restClient;
        this.expectedDimensions = expectedDimensions;
        this.expectedModelVersion = expectedModelVersion;
    }

    /** M-01: 검색 질문 하나를 벡터로 바꿉니다. */
    public float[] embedQuery(String text) {
        EmbeddingRequest request = EmbeddingRequest.of(
                EmbeddingInputType.QUERY, List.of(new EmbeddingInput(QUERY_INPUT_ID, text)));
        return send(request).getFirst().embedding();
    }

    /** M-02: 대화 묶음 1~32개를 요청과 같은 순서의 벡터로 바꿉니다. */
    public List<EmbeddingVector> embedDocuments(List<EmbeddingInput> inputs) {
        if (inputs.isEmpty() || inputs.size() > MAX_DOCUMENT_BATCH_SIZE) {
            throw new IllegalArgumentException("대화 묶음은 한 번에 1~32개만 보낼 수 있습니다.");
        }
        return send(EmbeddingRequest.of(EmbeddingInputType.DOCUMENT, inputs));
    }

    // P-01을 호출하고, 결과를 검증한 뒤 벡터 목록만 돌려준다.
    private List<EmbeddingVector> send(EmbeddingRequest request) {
        long start = System.nanoTime();
        try {
            var result = call(request);
            log.info("임베딩 완료 requestId={} duration={}ms", request.requestId(), (System.nanoTime() - start) / 1_000_000);
            return result;
        } catch (EmbeddingFailedException failure) {
            log.warn("임베딩 실패 requestId={} duration={}ms retryable={}", request.requestId(),
                    (System.nanoTime() - start) / 1_000_000, failure.isRetryable(), failure);
            throw failure;
        }
    }

    private List<EmbeddingVector> call(EmbeddingRequest request) {
        EmbeddingResponse response;
        try {
            response = restClient.post()
                    .uri(EMBEDDINGS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (httpRequest, httpResponse) -> {
                        HttpStatusCode status = httpResponse.getStatusCode();
                        log.warn("임베딩 서버 오류 응답 requestId={}, status={}", request.requestId(), status.value());
                        throw new EmbeddingFailedException(
                                "임베딩 서버 오류 응답: " + status.value(), status.is5xxServerError());
                    })
                    .body(EmbeddingResponse.class);
        } catch (RestClientException | HttpMessageConversionException e) {
            // 연결 실패, 시간 초과, 응답 JSON 해석 실패
            throw new EmbeddingFailedException("임베딩 서버 호출에 실패했습니다.", true, e);
        }

        validate(request, response);
        return response.items();
    }

    // 계약 버전·모델·차원·개수·inputId 순서·유한 수를 확인해 잘못된 벡터가 저장·검색에 쓰이지 않게 한다.
    private void validate(EmbeddingRequest request, EmbeddingResponse response) {
        if (response == null || response.items() == null) {
            throw invalidResponse("응답 본문이 비어 있습니다.");
        }
        if (response.contractVersion() != EmbeddingRequest.CONTRACT_VERSION) {
            throw invalidResponse("계약 버전이 다릅니다.");
        }
        if (!expectedModelVersion.equals(response.modelVersion()) || response.dimensions() != expectedDimensions) {
            throw invalidResponse("임베딩 모델 설정이 다릅니다.");
        }
        if (response.items().size() != request.items().size()) {
            throw invalidResponse("요청과 응답의 개수가 다릅니다.");
        }
        for (int i = 0; i < request.items().size(); i++) {
            EmbeddingVector vector = response.items().get(i);
            if (vector == null || !request.items().get(i).inputId().equals(vector.inputId())) {
                throw invalidResponse("inputId 순서가 요청과 다릅니다.");
            }
            if (vector.embedding() == null || vector.embedding().length != expectedDimensions) {
                throw invalidResponse("벡터 차원이 다릅니다.");
            }
            for (float value : vector.embedding()) {
                if (!Float.isFinite(value)) {
                    throw invalidResponse("벡터에 유한하지 않은 값이 있습니다.");
                }
            }
        }
    }

    // 응답이 계약과 다르면 설정 문제이므로 재시도하지 않는 실패로 만든다.
    private static EmbeddingFailedException invalidResponse(String reason) {
        return new EmbeddingFailedException(reason, false);
    }
}
