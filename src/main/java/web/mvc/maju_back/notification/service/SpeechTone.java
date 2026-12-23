package web.mvc.maju_back.notification.service;

/** 알림 문구의 말투다. 페르소나 말투에 맞춰 반말 또는 존댓말 문구를 고른다. */
public enum SpeechTone {
    // 말투 칩에서 반말을 고른 페르소나다.
    CASUAL,
    // 반말을 고르지 않았거나 말투를 모르는 페르소나다. 누가 보내도 무례하지 않게 존댓말(해요체)을 쓴다.
    POLITE
}
