package web.mvc.maju_back.notification.service;

import java.util.Arrays;
import java.util.stream.Stream;

/**
 * 알림을 보낼 수 있는 페르소나다. 이름은 알림 제목으로 쓴다.
 * 관계는 프론트에서 고른 칩을 쉼표로 이어 붙인 글자다. 예: "가족,회사 동료"
 * 말투는 첫 줄이 칩, 줄바꿈 뒤가 메모인 글자다. 예: "반말,다정한\n밥은 먹었어?를 자주 말해요"
 */
public record AnniversaryPersona(Long id, String name, String relationship, String speechStyle) {

    // 프론트가 칩을 이어 붙일 때 쓰는 구분자와 같아야 한다.
    private static final String CHIP_SEPARATOR = ",";
    // 프론트가 말투 칩과 메모를 나눌 때 쓰는 구분자와 같아야 한다.
    private static final String MEMO_SEPARATOR = "\n";
    // 프론트 말투 칩 중 반말 칩의 이름이다.
    private static final String CASUAL_SPEECH_CHIP = "반말";

    /**
     * 이 공휴일을 보낼 대상인지 본다.
     * 칩 이름과 정확히 같은 조각이 있어야 한다. "가족같은 친구"가 가족으로 잡히지 않게 한다.
     */
    public boolean matches(HolidayAudience audience) {
        String chip = audience.relationshipChip();
        if (chip == null) {
            return true;
        }
        return chips(relationship).anyMatch(chip::equals);
    }

    /**
     * 말투 칩에 반말이 있으면 반말, 아니면 존댓말이다.
     * 칩이 있는 첫 줄만 본다. 메모에 "반말은 안 써요"처럼 반말이라는 글자가 있어도 반말로 잡히지 않게 한다.
     */
    public SpeechTone tone() {
        if (speechStyle == null) {
            return SpeechTone.POLITE;
        }
        String chipLine = speechStyle.split(MEMO_SEPARATOR, 2)[0];
        return chips(chipLine).anyMatch(CASUAL_SPEECH_CHIP::equals) ? SpeechTone.CASUAL : SpeechTone.POLITE;
    }

    // 칩 글자를 쉼표로 나누고 앞뒤 공백을 지운다. 비어 있으면 아무 칩도 없다.
    private static Stream<String> chips(String text) {
        if (text == null || text.isBlank()) {
            return Stream.empty();
        }
        return Arrays.stream(text.split(CHIP_SEPARATOR)).map(String::trim);
    }
}
