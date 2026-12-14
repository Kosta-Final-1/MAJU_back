package web.mvc.maju_back.chat.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * M-01 요청 DTO의 입력 검증 규칙을 확인하는 테스트
 */
public class ChatContextRequestTest {

    private static final String VALID_ID = "1";
    private static final String VALID_QUERY_TEXT = "질문";
    private static final String LONG_MAX_ID = String.valueOf(Long.MAX_VALUE);
    private static final String LONG_MAX_PLUS_ONE_ID = "9223372036854775808";

    private static ValidatorFactory factory;
    private static Validator validator;

    /** 테스트 전체에서 쓸 Validator를 한 번만 만든다. */
    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    /** 테스트가 끝나면 ValidatorFactory 자원을 닫는다. */
    @AfterAll
    static void tearDown() {
        factory.close();
    }

    /** 모든 값이 정상이면 위반이 없다. */
    @Test
    void acceptsValidRequest() {
        assertTrue(violatedPaths(new ChatContextRequest(VALID_ID, VALID_ID, VALID_QUERY_TEXT, 5)).isEmpty());
    }

    /** Long 최댓값 ID는 허용한다. */
    @Test
    void acceptsLongMaxValueIds() {
        assertTrue(violatedPaths(new ChatContextRequest(LONG_MAX_ID, LONG_MAX_ID, VALID_QUERY_TEXT, 5)).isEmpty());
    }

    /** Long 최댓값을 넘는 회원 ID는 범위 검사에서 거부한다. */
    @Test
    void rejectsRequesterMemberIdOverLongMax() {
        ChatContextRequest request = new ChatContextRequest(LONG_MAX_PLUS_ONE_ID, VALID_ID, VALID_QUERY_TEXT, 5);

        assertEquals(Set.of("requesterMemberIdInLongRange"), violatedPaths(request));
    }

    /** Long 최댓값을 넘는 메시지 ID는 범위 검사에서 거부한다. */
    @Test
    void rejectsBeforeMessageIdOverLongMax() {
        ChatContextRequest request = new ChatContextRequest(VALID_ID, LONG_MAX_PLUS_ONE_ID, VALID_QUERY_TEXT, 5);

        assertEquals(Set.of("beforeMessageIdInLongRange"), violatedPaths(request));
    }

    /** 회원 ID가 없거나 비어 있으면 거부한다. */
    @ParameterizedTest
    @NullAndEmptySource
    void rejectsMissingRequesterMemberId(String requesterMemberId) {
        ChatContextRequest request = new ChatContextRequest(requesterMemberId, VALID_ID, VALID_QUERY_TEXT, 5);

        assertEquals(Set.of("requesterMemberId"), violatedPaths(request));
    }

    /** 메시지 ID가 없거나 비어 있으면 거부한다. */
    @ParameterizedTest
    @NullAndEmptySource
    void rejectsMissingBeforeMessageId(String beforeMessageId) {
        ChatContextRequest request = new ChatContextRequest(VALID_ID, beforeMessageId, VALID_QUERY_TEXT, 5);

        assertEquals(Set.of("beforeMessageId"), violatedPaths(request));
    }

    /** 질문 내용이 없거나 비어 있으면 거부한다. */
    @ParameterizedTest
    @NullAndEmptySource
    void rejectsMissingQueryText(String queryText) {
        ChatContextRequest request = new ChatContextRequest(VALID_ID, VALID_ID, queryText, 5);

        assertEquals(Set.of("queryText"), violatedPaths(request));
    }

    /** topK를 생략하면 기본값 5가 들어가고 검증을 통과한다. */
    @Test
    void appliesDefaultTopKWhenOmitted() {
        ChatContextRequest request = new ChatContextRequest(VALID_ID, VALID_ID, VALID_QUERY_TEXT, null);

        assertEquals(ChatContextRequest.DEFAULT_TOP_K, request.topK());
        assertTrue(violatedPaths(request).isEmpty());
    }

    /** topK 경계값 1과 10은 허용한다. */
    @ParameterizedTest
    @ValueSource(ints = {1, 10})
    void acceptsTopKBoundary(int topK) {
        assertTrue(violatedPaths(new ChatContextRequest(VALID_ID, VALID_ID, VALID_QUERY_TEXT, topK)).isEmpty());
    }

    /** topK가 범위 밖인 0과 11은 거부한다. */
    @ParameterizedTest
    @ValueSource(ints = {0, 11})
    void rejectsTopKOutOfRange(int topK) {
        ChatContextRequest request = new ChatContextRequest(VALID_ID, VALID_ID, VALID_QUERY_TEXT, topK);

        assertEquals(Set.of("topK"), violatedPaths(request));
    }

    // 위반된 필드 경로만 모아서 어떤 규칙이 실패했는지 비교하기 쉽게 만든다.
    private Set<String> violatedPaths(ChatContextRequest request) {
        return validator.validate(request).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }





}
