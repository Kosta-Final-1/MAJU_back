package web.mvc.maju_back.chat.ai;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.Resource;

/** 프롬프트 파일을 읽어 하나의 글로 만듭니다. */
final class ChatPromptFiles {

    private ChatPromptFiles() {
    }

    /** 기능별 규칙 뒤에 답장·후보 생성이 함께 쓰는 공통 규칙을 이어 붙입니다. */
    static String join(Resource specificRules, Resource commonRules) {
        try {
            return specificRules.getContentAsString(StandardCharsets.UTF_8).strip()
                    + "\n\n" + commonRules.getContentAsString(StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException("프롬프트 파일을 읽지 못했습니다.", e);
        }
    }
}
