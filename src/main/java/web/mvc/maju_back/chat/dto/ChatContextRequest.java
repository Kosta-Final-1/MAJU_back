package web.mvc.maju_back.chat.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;

import org.hibernate.validator.constraints.CodePointLength;

/**
 * M-01 대화 문맥 구성 내부 API의 요청 본문
 */
public record ChatContextRequest(
        @NotBlank @Pattern(regexp = POSITIVE_ID_PATTERN) String requesterMemberId,
        @NotBlank @Pattern(regexp = POSITIVE_ID_PATTERN) String beforeMessageId,
        @NotBlank @CodePointLength(max = MAX_QUERY_TEXT_LENGTH) String queryText,
        @Min(MIN_TOP_K) @Max(MAX_TOP_K) Integer topK
) {

    public static final String POSITIVE_ID_PATTERN = "^[1-9][0-9]{0,18}$";
    public static final int MAX_QUERY_TEXT_LENGTH = 4000;
    public static final int DEFAULT_TOP_K = 5;
    public static final int MIN_TOP_K = 1;
    public static final int MAX_TOP_K = 10;

    /** topK를 생략하면 기본값을 채웁니다. */
    public ChatContextRequest {
        if (topK == null) {
            topK = DEFAULT_TOP_K;
        }
    }

    /** 요청 회원 ID가 Long 범위를 넘지 않는지 검사합니다. */
    @AssertTrue(message = "requesterMemberId는 Long 범위의 양수여야 합니다.")
    public boolean isRequesterMemberIdInLongRange() {
        return isNullOrLongRange(requesterMemberId);
    }

    /** 현재 질문 메시지 ID가 Long 범위를 넘지 않는지 검사합니다. */
    @AssertTrue(message = "beforeMessageId는 Long 범위의 양수여야 합니다.")
    public boolean isBeforeMessageIdInLongRange() {
        return isNullOrLongRange(beforeMessageId);
    }

    @Override
    public String toString() {
        return "ChatContextRequest[requesterMemberId=" + requesterMemberId
                + ", beforeMessageId=" + beforeMessageId
                + ", queryText=withheld, topK=" + topK + "]";
    }

    // null이나 형식 오류는 @NotBlank·@Pattern이 따로 잡으므로 여기서는 통과시킨다.
    private static boolean isNullOrLongRange(String value) {
        if (value == null || !value.matches(POSITIVE_ID_PATTERN)) {
            return true;
        }
        try {
            Long.parseLong(value);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
