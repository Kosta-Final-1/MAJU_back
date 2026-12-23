package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AnniversaryMessagesTest {

    private final AnniversaryMessages messages = new AnniversaryMessages();

    @Test
    @DisplayName("시간대마다 다른 문구를 쓴다")
    void differentTextPerSlot() {
        Set<String> anniversary = Set.of("기념");

        assertThat(messages.content(anniversary, NotificationSlot.MORNING, SpeechTone.CASUAL))
                .isNotEqualTo(messages.content(anniversary, NotificationSlot.AFTERNOON, SpeechTone.CASUAL))
                .isNotEqualTo(messages.content(anniversary, NotificationSlot.EVENING, SpeechTone.CASUAL));
    }

    @Test
    @DisplayName("카테고리가 여러 개면 이별 문구를 먼저 고른다")
    void farewellComesFirst() {
        assertThat(messages.content(Set.of("축하", "이별"), NotificationSlot.MORNING, SpeechTone.CASUAL))
                .isEqualTo(messages.content(Set.of("이별"), NotificationSlot.MORNING, SpeechTone.CASUAL));
    }

    @Test
    @DisplayName("카테고리가 없거나 직접 입력한 카테고리만 있으면 기념일 문구를 쓴다")
    void defaultsToAnniversary() {
        String anniversary = messages.content(Set.of("기념"), NotificationSlot.EVENING, SpeechTone.CASUAL);

        assertThat(messages.content(Set.of(), NotificationSlot.EVENING, SpeechTone.CASUAL)).isEqualTo(anniversary);
        assertThat(messages.content(Set.of("결혼기념일"), NotificationSlot.EVENING, SpeechTone.CASUAL))
                .isEqualTo(anniversary);
    }

    @Test
    @DisplayName("존댓말 페르소나는 존댓말 문구를 쓴다")
    void politeText() {
        assertThat(messages.content(Set.of("이별"), NotificationSlot.MORNING, SpeechTone.POLITE))
                .isEqualTo("오늘은 마음이 좀 쓰이는 날이죠. 괜찮으세요?");
    }

    @Test
    @DisplayName("모든 카테고리·시간대에서 반말과 존댓말 문구가 다르다")
    void casualAndPoliteDiffer() {
        Set<String> categories = Set.of("이별", "축하", "기념", "약속", "감사", "전환점", "일상");
        for (String category : categories) {
            for (NotificationSlot slot : NotificationSlot.values()) {
                assertThat(messages.content(Set.of(category), slot, SpeechTone.CASUAL))
                        .isNotEqualTo(messages.content(Set.of(category), slot, SpeechTone.POLITE));
            }
        }
    }

    @Test
    @DisplayName("날짜 없는 기억 문구는 시간대·말투마다 비어 있지 않고 서로 다르다")
    void undatedTexts() {
        for (SpeechTone tone : SpeechTone.values()) {
            String[] texts = Arrays.stream(NotificationSlot.values())
                    .map(slot -> messages.undatedContent(slot, tone))
                    .toArray(String[]::new);
            assertThat(texts).allSatisfy(text -> assertThat(text).isNotBlank()).doesNotHaveDuplicates();
        }
        assertThat(messages.undatedContent(NotificationSlot.MORNING, SpeechTone.POLITE))
                .isEqualTo("오늘, 예전에 남겨 둔 우리 기억이 생각났어요.");
    }
}
