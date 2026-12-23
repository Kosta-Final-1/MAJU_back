package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AnniversaryMessagesTest {

    private final AnniversaryMessages messages = new AnniversaryMessages();

    @Test
    @DisplayName("시간대마다 다른 문구를 쓴다")
    void differentTextPerSlot() {
        Set<String> anniversary = Set.of("기념");

        assertThat(messages.content(anniversary, NotificationSlot.MORNING))
                .isNotEqualTo(messages.content(anniversary, NotificationSlot.AFTERNOON))
                .isNotEqualTo(messages.content(anniversary, NotificationSlot.EVENING));
    }

    @Test
    @DisplayName("카테고리가 여러 개면 이별 문구를 먼저 고른다")
    void farewellComesFirst() {
        assertThat(messages.content(Set.of("축하", "이별"), NotificationSlot.MORNING))
                .isEqualTo(messages.content(Set.of("이별"), NotificationSlot.MORNING));
    }

    @Test
    @DisplayName("카테고리가 없거나 직접 입력한 카테고리만 있으면 기념일 문구를 쓴다")
    void defaultsToAnniversary() {
        String anniversary = messages.content(Set.of("기념"), NotificationSlot.EVENING);

        assertThat(messages.content(Set.of(), NotificationSlot.EVENING)).isEqualTo(anniversary);
        assertThat(messages.content(Set.of("결혼기념일"), NotificationSlot.EVENING)).isEqualTo(anniversary);
    }
}
