package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AnniversaryPlannerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 15);
    private static final Long MEMBER_ID = 1L;
    private static final AnniversaryPersona ZENNAM = new AnniversaryPersona(10L, "젠남", "회사 동료", "반말");
    private static final AnniversaryPersona MOM = new AnniversaryPersona(11L, "엄마", "가족", "반말,다정한");
    private static final AnniversaryPersona PUPPY = new AnniversaryPersona(12L, "뭉치", "반려동물", "반말");
    private static final Map<Long, List<AnniversaryPersona>> PERSONAS = Map.of(MEMBER_ID, List.of(ZENNAM, MOM, PUPPY));

    // 계획 규칙은 날짜 있는 기억 목록을 줄 세운 결과로 확인한다. 줄 세우기 자체는 OccasionCollectorTest에서 따로 본다.
    private final OccasionCollector collector = new OccasionCollector(new AnniversaryMessages(), new HolidayMessages());
    private final AnniversaryPlanner planner = new AnniversaryPlanner();

    @Test
    @DisplayName("나의 날은 아침에 ACTIVE 페르소나 모두가 보낸다")
    void myDayMorningSendsFromAllPersonas() {
        List<PlannedNotification> planned = plan(NotificationSlot.MORNING, List.of(myDay(100L)));

        assertThat(planned).extracting(PlannedNotification::title).containsExactly("젠남", "엄마", "뭉치");
        assertThat(planned).allSatisfy(notification -> {
            assertThat(notification.occasionKey()).isEqualTo("MEMORY:100:MORNING");
            assertThat(notification.occasionDate()).isEqualTo(TODAY);
            assertThat(notification.memberId()).isEqualTo(MEMBER_ID);
        });
    }

    @Test
    @DisplayName("오후와 저녁에는 한 명씩만 보내고, 두 시간대의 사람이 다르다")
    void afternoonAndEveningSendFromOneDifferentPersona() {
        List<PlannedNotification> afternoon = plan(NotificationSlot.AFTERNOON, List.of(myDay(100L)));
        List<PlannedNotification> evening = plan(NotificationSlot.EVENING, List.of(myDay(100L)));

        assertThat(afternoon).hasSize(1);
        assertThat(evening).hasSize(1);
        assertThat(afternoon.getFirst().personaId()).isNotEqualTo(evening.getFirst().personaId());
        assertThat(afternoon.getFirst().occasionKey()).isEqualTo("MEMORY:100:AFTERNOON");
        assertThat(evening.getFirst().occasionKey()).isEqualTo("MEMORY:100:EVENING");
    }

    @Test
    @DisplayName("같은 기념일(같은 월·일)이어도 오후에 보내는 사람은 해마다 바뀌고, 세 해면 세 명이 한 번씩 보낸다")
    void afternoonSenderRotatesByYear() {
        // 날짜를 하루라도 바꾸면 해마다 바뀌는지 제대로 확인할 수 없어서, 정확히 같은 월·일로만 비교한다.
        Long thisYear = afternoonSender(TODAY);
        Long nextYear = afternoonSender(TODAY.plusYears(1));
        Long yearAfter = afternoonSender(TODAY.plusYears(2));

        assertThat(nextYear).isNotEqualTo(thisYear);
        assertThat(List.of(thisYear, nextYear, yearAfter)).containsExactlyInAnyOrder(ZENNAM.id(), MOM.id(), PUPPY.id());
    }

    private Long afternoonSender(LocalDate date) {
        return plan(date, NotificationSlot.AFTERNOON, List.of(myDay(100L)), Map.of(), PERSONAS)
                .getFirst().personaId();
    }

    @Test
    @DisplayName("페르소나가 정해진 기억은 그 페르소나만 보낸다")
    void personaMemorySendsOnlyFromThatPersona() {
        List<AnniversaryTarget> targets = List.of(target(200L, MOM.id()));

        for (NotificationSlot slot : NotificationSlot.values()) {
            assertThat(plan(slot, targets)).extracting(PlannedNotification::personaId).containsExactly(MOM.id());
        }
    }

    @Test
    @DisplayName("한 기억이 두 페르소나에게 있으면 아침에는 둘 다, 오후에는 둘 중 한 명이 보낸다")
    void memoryForTwoPersonas() {
        List<AnniversaryTarget> targets = List.of(target(300L, ZENNAM.id()), target(300L, PUPPY.id()));

        assertThat(plan(NotificationSlot.MORNING, targets)).extracting(PlannedNotification::personaId)
                .containsExactly(ZENNAM.id(), PUPPY.id());
        assertThat(plan(NotificationSlot.AFTERNOON, targets)).extracting(PlannedNotification::personaId)
                .hasSize(1).isSubsetOf(ZENNAM.id(), PUPPY.id());
    }

    @Test
    @DisplayName("같은 날 기념일이 두 개면 아침 A, 오후 B, 저녁 A로 나눠 보낸다")
    void twoMemoriesAreSplitAcrossSlots() {
        List<AnniversaryTarget> targets = List.of(target(400L, ZENNAM.id()), target(401L, ZENNAM.id()));

        assertThat(memoryOf(plan(NotificationSlot.MORNING, targets))).isEqualTo(400L);
        assertThat(memoryOf(plan(NotificationSlot.AFTERNOON, targets))).isEqualTo(401L);
        assertThat(memoryOf(plan(NotificationSlot.EVENING, targets))).isEqualTo(400L);
    }

    @Test
    @DisplayName("같은 날 기념일이 네 개면 앞의 세 개만 시간대마다 보낸다")
    void onlyThreeMemoriesPerDay() {
        List<AnniversaryTarget> targets = List.of(
                target(500L, ZENNAM.id()), target(501L, ZENNAM.id()),
                target(502L, ZENNAM.id()), target(503L, ZENNAM.id()));

        assertThat(memoryOf(plan(NotificationSlot.MORNING, targets))).isEqualTo(500L);
        assertThat(memoryOf(plan(NotificationSlot.AFTERNOON, targets))).isEqualTo(501L);
        assertThat(memoryOf(plan(NotificationSlot.EVENING, targets))).isEqualTo(502L);
    }

    @Test
    @DisplayName("회원마다 따로 계획하고, 보낼 페르소나가 없으면 알림을 만들지 않는다")
    void plansPerMemberAndSkipsWithoutPersonas() {
        AnniversaryTarget otherMember = new AnniversaryTarget(9L, 600L, 2L, null, "남의 기억", TODAY);

        List<PlannedNotification> planned = plan(NotificationSlot.MORNING, List.of(target(200L, MOM.id()), otherMember));

        assertThat(planned).extracting(PlannedNotification::memberId).containsOnly(MEMBER_ID);
    }

    @Test
    @DisplayName("본문은 카테고리로 고르고 기억 제목은 넣지 않는다")
    void contentUsesCategoryWithoutTitle() {
        AnniversaryTarget secretTitle = new AnniversaryTarget(1L, 700L, MEMBER_ID, ZENNAM.id(), "아빠 돌아가신 날", TODAY);

        List<PlannedNotification> planned = plan(TODAY, NotificationSlot.MORNING, List.of(secretTitle),
                Map.of(700L, Set.of("이별")), PERSONAS);

        assertThat(planned.getFirst().content()).isEqualTo("오늘은 마음이 좀 쓰이는 날이지. 괜찮아?");
        assertThat(planned.getFirst().content()).doesNotContain("아빠 돌아가신 날");
    }

    @Test
    @DisplayName("본문은 보내는 페르소나 말투에 맞춰, 반말 칩이 없으면 존댓말로 보낸다")
    void contentFollowsPersonaTone() {
        AnniversaryPersona polite = new AnniversaryPersona(13L, "선생님", "회사 동료", "짧고 담백하게");
        AnniversaryTarget myDay = new AnniversaryTarget(1L, 800L, MEMBER_ID, null, "나의 날", TODAY);

        List<PlannedNotification> planned = plan(TODAY, NotificationSlot.MORNING, List.of(myDay),
                Map.of(800L, Set.of("이별")), Map.of(MEMBER_ID, List.of(ZENNAM, polite)));

        assertThat(planned).extracting(PlannedNotification::content).containsExactly(
                "오늘은 마음이 좀 쓰이는 날이지. 괜찮아?",
                "오늘은 마음이 좀 쓰이는 날이죠. 괜찮으세요?");
    }

    private List<PlannedNotification> plan(NotificationSlot slot, List<AnniversaryTarget> targets) {
        return plan(TODAY, slot, targets, Map.of(), PERSONAS);
    }

    private List<PlannedNotification> plan(LocalDate today, NotificationSlot slot, List<AnniversaryTarget> targets,
                                           Map<Long, Set<String>> categories,
                                           Map<Long, List<AnniversaryPersona>> personas) {
        return planner.plan(today, slot,
                collector.collect(targets, categories, List.of(), Optional.empty(), personas, Map.of()));
    }

    private Long memoryOf(List<PlannedNotification> planned) {
        return planned.getFirst().memoryInfoId();
    }

    private AnniversaryTarget myDay(Long memoryInfoId) {
        return target(memoryInfoId, null);
    }

    private AnniversaryTarget target(Long memoryInfoId, Long personaId) {
        return new AnniversaryTarget(memoryInfoId * 10, memoryInfoId, MEMBER_ID, personaId, "제목", TODAY);
    }
}
