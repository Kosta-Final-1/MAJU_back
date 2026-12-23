package web.mvc.maju_back.notification.service;

import java.util.List;

/**
 * 한 가지 날에 보낼 문구 묶음이다. 반말·존댓말마다 아침·오후·저녁 문구가 하나씩 있다.
 * 기념일 문구와 공휴일 문구가 같은 모양이라 함께 쓴다.
 */
record ToneTexts(List<String> casual, List<String> polite) {

    // 시간대 수와 문구 수가 다르면 어떤 시간대에 문구가 없게 되므로 만들 때 바로 막는다.
    ToneTexts {
        int slotCount = NotificationSlot.values().length;
        if (casual.size() != slotCount || polite.size() != slotCount) {
            throw new IllegalArgumentException("시간대마다 문구가 하나씩 있어야 한다.");
        }
    }

    /** 말투로 묶음을 고르고, 시간대 순서(아침 0, 오후 1, 저녁 2)로 문구를 꺼낸다. */
    String text(NotificationSlot slot, SpeechTone tone) {
        List<String> texts = tone == SpeechTone.CASUAL ? casual : polite;
        return texts.get(slot.ordinal());
    }
}
