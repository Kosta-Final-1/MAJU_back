package web.mvc.maju_back.memory.domain.constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Getter
public enum YearApprox {
    LONG_AGO("오래전"),
    FAR_FUTURE("먼 훗날");

    private final String yearLabel;
}
