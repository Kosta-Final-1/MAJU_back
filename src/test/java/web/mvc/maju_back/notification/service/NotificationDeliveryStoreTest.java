package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import web.mvc.maju_back.common.config.JpaAuditingConfig;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.notification.domain.NotificationDelivery;
import web.mvc.maju_back.notification.repository.NotificationDeliveryRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.repository.PersonaRepository;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import({JpaAuditingConfig.class, NotificationDeliveryStore.class})
class NotificationDeliveryStoreTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 15);

    @Autowired
    private NotificationDeliveryStore store;
    @Autowired
    private NotificationDeliveryRepository deliveryRepository;
    @Autowired
    private MemberRepository memberRepository;
    @Autowired
    private PersonaRepository personaRepository;

    private PlannedNotification planned;

    @BeforeEach
    void setUp() {
        Member member = memberRepository.save(new Member("store@example.com", "test-hash", "테스트"));
        Persona persona = personaRepository.save(
                Persona.create(member, new PersonaInfo("젠남", "강아지", "가족", null, null, null)));
        planned = new PlannedNotification(member.getId(), 100L, persona.getId(),
                "MEMORY:100:MORNING", TODAY, "젠남", "좋은 아침!");
    }

    @Test
    @DisplayName("처음이면 기록을 새로 만들고, 보내기 전이라 sent_at은 비어 있다")
    void createsDeliveryWhenFirst() {
        Long id = store.claim(planned).orElseThrow();

        NotificationDelivery saved = deliveryRepository.findById(id).orElseThrow();
        assertThat(saved.getOccasionKey()).isEqualTo("MEMORY:100:MORNING");
        assertThat(saved.getOccasionDate()).isEqualTo(TODAY);
        assertThat(saved.getTitle()).isEqualTo("젠남");
        assertThat(saved.getContent()).isEqualTo("좋은 아침!");
        assertThat(saved.getSentAt()).isNull();
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("못 보낸 기록이 있으면 새로 만들지 않고 그 기록으로 다시 보낸다")
    void reusesUnsentDelivery() {
        Long first = store.claim(planned).orElseThrow();

        Optional<Long> second = store.claim(planned);

        assertThat(second).contains(first);
        assertThat(deliveryRepository.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("이미 보낸 알림이면 빈 값을 돌려줘 건너뛰게 한다")
    void skipsSentDelivery() {
        Long id = store.claim(planned).orElseThrow();
        store.markSent(id, Instant.parse("2026-03-15T00:00:05Z"));

        assertThat(store.claim(planned)).isEmpty();
        assertThat(deliveryRepository.findById(id).orElseThrow().getSentAt())
                .isEqualTo(Instant.parse("2026-03-15T00:00:05Z"));
    }

    @Test
    @DisplayName("오늘 이 시간대에 회원마다 정해 둔 기념일과 페르소나를 보냈든 못 보냈든 모두 모은다")
    void collectsSlotPlansByMember() {
        Long sent = store.claim(planned).orElseThrow();
        store.markSent(sent, Instant.now());
        store.claim(new PlannedNotification(planned.memberId(), 101L, planned.personaId(),
                "MEMORY:101:MORNING", TODAY, "젠남", "또 다른 기념일"));
        store.claim(new PlannedNotification(planned.memberId(), 100L, planned.personaId(),
                "MEMORY:100:AFTERNOON", TODAY, "젠남", "오후 인사"));
        store.claim(new PlannedNotification(planned.memberId(), 100L, planned.personaId(),
                "MEMORY:100:MORNING", TODAY.minusDays(1), "젠남", "어제"));

        Map<Long, Set<String>> plans = store.slotPlansByMember(TODAY, NotificationSlot.MORNING);

        Long personaId = planned.personaId();
        assertThat(plans).containsOnlyKeys(planned.memberId());
        assertThat(plans.get(planned.memberId())).containsExactlyInAnyOrder(
                "MEMORY:100:MORNING#" + personaId, "MEMORY:101:MORNING#" + personaId);
    }

    @Test
    @DisplayName("시간대가 다르면 다른 알림으로 따로 기록한다")
    void differentSlotIsSeparate() {
        Long morning = store.claim(planned).orElseThrow();
        store.markSent(morning, Instant.now());

        PlannedNotification afternoon = new PlannedNotification(planned.memberId(), 100L, planned.personaId(),
                "MEMORY:100:AFTERNOON", TODAY, "젠남", "오후 인사");

        assertThat(store.claim(afternoon)).isPresent();
        assertThat(deliveryRepository.count()).isEqualTo(2);
    }
}
