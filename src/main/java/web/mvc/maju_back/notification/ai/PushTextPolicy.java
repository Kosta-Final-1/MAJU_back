package web.mvc.maju_back.notification.ai;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * AI가 쓴 알림 문구를 그대로 보내도 되는지 검사한다.
 * AI가 프롬프트 규칙을 꼭 지킨다는 보장이 없어서, 코드에서 한 번 더 거른다.
 */
public final class PushTextPolicy {

    // 프롬프트는 40자 안팎을 부탁한다. 조금 넘는 건 봐주고, 잠금 화면에서 많이 잘릴 만큼 긴 것만 버린다.
    static final int MAX_LENGTH = 60;

    // 정규식 \R은 \n, \r 말고도 U+0085, U+2028, U+2029 같은 유니코드 줄바꿈까지 잡는다.
    private static final Pattern LINE_BREAK = Pattern.compile("\\R");

    private PushTextPolicy() {
    }

    /** 보내도 되면 앞뒤 공백을 지운 문구를, 아니면 비어 있는 값을 돌려준다. */
    public static Optional<String> accept(String text) {
        if (text == null) {
            return Optional.empty();
        }
        String stripped = text.strip();
        if (stripped.isEmpty() || hasLineBreak(stripped) || tooLong(stripped)) {
            return Optional.empty();
        }
        return Optional.of(stripped);
    }

    // 줄이 바뀌면 "한 문장" 규칙을 어긴 것이다. 설명이나 여러 메시지가 섞였을 수 있다.
    private static boolean hasLineBreak(String text) {
        return LINE_BREAK.matcher(text).find();
    }

    // 이모지를 한 글자로 세려고 code point로 센다.
    private static boolean tooLong(String text) {
        return text.codePointCount(0, text.length()) > MAX_LENGTH;
    }
}
