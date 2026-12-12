package web.mvc.maju_back.memory.domain.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Getter
public enum MemoryCategory {
    DAILY("일상"),
    ANNIVERSARY("기념"),
    FAREWELL("이별"),
    PROMISE("약속"),
    CONGRATULATION("축하"),
    GRATITUDE("감사"),
    SECRET("비밀"),
    REGRET("후회"),
    DARK_HISTORY("흑역사"),
    TURNING_POINT("전환점");

    private final String categoryName;
}
