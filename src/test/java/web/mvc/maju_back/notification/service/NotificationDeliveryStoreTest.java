package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import web.mvc.maju_back.common.config.JpaAuditingConfig;
import web.mvc.maju_back.notification.domain.NotificationDelivery;
import web.mvc.maju_back.notification.repository.NotificationDeliveryRepository;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import({JpaAuditingConfig.class, NotificationDeliveryStore.class})
class NotificationDeliveryStoreTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 15);

    @Autowired
    private NotificationDeliveryStore store;
    @Autowired
    private NotificationDeliveryRepository deliveryRepository;

    @Test
    @DisplayName("계획을 보내기 전에 모두 저장하고, 저장한 순서대로 못 보낸 것을 꺼낸다")
    void savesPlansBeforeSending() {
        store.savePlans(List.of(plan(1L, 10L, "MEMORY:100:MORNING"), plan(1L, 11L, "MEMORY:100:MORNING")));

        List<NotificationDelivery> unsent = store.findUnsent(TODAY, NotificationSlot.MORNING);

        assertThat(unsent).extracting(NotificationDelivery::getPersonaId).containsExactly(10L, 11L);
        assertThat(unsent).allSatisfy(delivery -> {
            assertThat(delivery.getSentAt()).isNull();
            assertThat(delivery.getCreatedAt()).isNotNull();
            assertThat(delivery.getTitle()).isEqualTo("젠남");
            assertThat(delivery.getContent()).isEqualTo("좋은 아침!");
            assertThat(delivery.memoryInfoId()).isEqualTo(100L);
        });
    }

    @Test
    @DisplayName("보냄 표시를 한 알림은 못 보낸 목록에서 빠진다")
    void sentDeliveryIsNotUnsent() {
        store.savePlans(List.of(plan(1L, 10L, "MEMORY:100:MORNING"), plan(1L, 11L, "MEMORY:100:MORNING")));
        Long first = store.findUnsent(TODAY, NotificationSlot.MORNING).getFirst().getId();

        store.markSent(first, Instant.parse("2026-03-15T00:00:05Z"));

        assertThat(store.findUnsent(TODAY, NotificationSlot.MORNING))
                .extracting(NotificationDelivery::getPersonaId).containsExactly(11L);
        assertThat(deliveryRepository.findById(first).orElseThrow().getSentAt())
                .isEqualTo(Instant.parse("2026-03-15T00:00:05Z"));
    }

    @Test
    @DisplayName("오늘 이 시간대 계획이 있는 회원만 모으고, 다른 시간대·다른 날은 보지 않는다")
    void membersWithPlanOnlyForTodaySlot() {
        store.savePlans(List.of(
                plan(1L, 10L, "MEMORY:100:MORNING"),
                plan(2L, 20L, "MEMORY:200:AFTERNOON"),
                new PlannedNotification(3L, 300L, 30L, "MEMORY:300:MORNING", TODAY.minusDays(1), "젠남", "어제")));

        assertThat(store.membersWithPlan(TODAY, NotificationSlot.MORNING)).containsExactly(1L);
        assertThat(store.findUnsent(TODAY, NotificationSlot.MORNING))
                .extracting(NotificationDelivery::getMemberId).containsExactly(1L);
    }

    private PlannedNotification plan(Long memberId, Long personaId, String key) {
        return new PlannedNotification(memberId, 100L, personaId, key, TODAY, "젠남", "좋은 아침!");
    }
}
