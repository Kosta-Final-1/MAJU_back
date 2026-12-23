package web.mvc.maju_back.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NotificationDeliveryTest {

    @Test
    @DisplayName("날짜 있는 기억 키는 운영 DB에 저장된 모양 그대로 만들고 읽는다")
    void memoryKeyKeepsExistingShape() {
        String key = NotificationDelivery.memoryKey(12L, "MORNING");
        NotificationDelivery delivery = delivery(key);

        assertThat(key).isEqualTo("MEMORY:12:MORNING");
        assertThat(delivery.occasionType()).isEqualTo(OccasionType.MEMORY);
        assertThat(delivery.occasionId()).isEqualTo("12");
        assertThat(delivery.memoryInfoId()).isEqualTo(12L);
        assertThat(delivery.undatedMemoryInfoId()).isNull();
    }

    @Test
    @DisplayName("날짜 없는 기억 키는 기억 id를 담고, 날짜 있는 기억 id로는 읽히지 않는다")
    void undatedKey() {
        String key = NotificationDelivery.undatedKey(7L, "EVENING");
        NotificationDelivery delivery = delivery(key);

        assertThat(key).isEqualTo("UNDATED:7:EVENING");
        assertThat(delivery.occasionType()).isEqualTo(OccasionType.UNDATED);
        assertThat(delivery.undatedMemoryInfoId()).isEqualTo(7L);
        assertThat(delivery.memoryInfoId()).isNull();
    }

    @Test
    @DisplayName("공휴일 키는 공휴일 이름을 담고, 기억 id로는 읽히지 않는다")
    void holidayKey() {
        String key = NotificationDelivery.holidayKey("CHRISTMAS", "AFTERNOON");
        NotificationDelivery delivery = delivery(key);

        assertThat(key).isEqualTo("HOLIDAY:CHRISTMAS:AFTERNOON");
        assertThat(delivery.occasionType()).isEqualTo(OccasionType.HOLIDAY);
        assertThat(delivery.occasionId()).isEqualTo("CHRISTMAS");
        assertThat(delivery.memoryInfoId()).isNull();
        assertThat(delivery.undatedMemoryInfoId()).isNull();
    }

    @Test
    @DisplayName("모르는 키는 종류와 기억 id가 비어 있어 재시도 확인에서 걸러진다")
    void unknownKey() {
        NotificationDelivery unknown = delivery("BIRTHDAY:1:MORNING");
        NotificationDelivery noSeparator = delivery("MEMORY");

        assertThat(unknown.occasionType()).isNull();
        assertThat(unknown.memoryInfoId()).isNull();
        assertThat(noSeparator.occasionType()).isNull();
        assertThat(noSeparator.occasionId()).isNull();
    }

    private NotificationDelivery delivery(String occasionKey) {
        return new NotificationDelivery(1L, 10L, occasionKey, LocalDate.of(2026, 12, 25), "젠남", "메리 크리스마스!");
    }
}
