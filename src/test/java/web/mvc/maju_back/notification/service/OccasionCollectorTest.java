package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import web.mvc.maju_back.notification.domain.OccasionType;

class OccasionCollectorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);
    private static final Instant LAST_YEAR = Instant.parse("2025-12-25T03:00:00Z");
    private static final Long MEMBER_ID = 1L;
    private static final AnniversaryPersona ZENNAM = new AnniversaryPersona(10L, "젠남", "회사 동료", "반말");
    private static final AnniversaryPersona MOM = new AnniversaryPersona(11L, "엄마", "가족", "반말");
    private static final AnniversaryPersona TEAM_LEADER = new AnniversaryPersona(12L, "팀장님", "회사 동료", null);
    private static final Map<Long, List<AnniversaryPersona>> PERSONAS =
            Map.of(MEMBER_ID, List.of(ZENNAM, MOM, TEAM_LEADER));

    private final OccasionCollector collector = new OccasionCollector(new AnniversaryMessages(), new HolidayMessages());
    private final AnniversaryPlanner planner = new AnniversaryPlanner();

    @Test
    @DisplayName("날짜 있는 기억 → 공휴일 → 날짜 없는 기억 순서로 줄 세워, 아침·오후·저녁에 하나씩 보낸다")
    void ordersDatedThenHolidayThenUndated() {
        Map<Long, List<Occasion>> occasions = collector.collect(
                List.of(dated(100L, null)), Map.of(), List.of(undated(200L, null)),
                Optional.of(Holiday.CHRISTMAS), PERSONAS, PERSONAS);

        assertThat(occasions.get(MEMBER_ID)).extracting(Occasion::type)
                .containsExactly(OccasionType.MEMORY, OccasionType.HOLIDAY, OccasionType.UNDATED);
        assertThat(keysAt(occasions, NotificationSlot.MORNING)).containsOnly("MEMORY:100:MORNING");
        assertThat(keysAt(occasions, NotificationSlot.AFTERNOON)).containsExactly("HOLIDAY:CHRISTMAS:AFTERNOON");
        assertThat(keysAt(occasions, NotificationSlot.EVENING)).containsExactly("UNDATED:200:EVENING");
    }

    @Test
    @DisplayName("하루에 네 개 이상이면 앞의 세 개만 남긴다")
    void keepsOnlyThreeOccasions() {
        Map<Long, List<Occasion>> occasions = collector.collect(
                List.of(dated(100L, null), dated(101L, null)), Map.of(),
                List.of(undated(200L, null), undated(201L, null)), Optional.of(Holiday.CHRISTMAS), PERSONAS, PERSONAS);

        assertThat(occasions.get(MEMBER_ID)).extracting(Occasion::type)
                .containsExactly(OccasionType.MEMORY, OccasionType.MEMORY, OccasionType.HOLIDAY);
    }

    @Test
    @DisplayName("어버이날은 가족 페르소나만 보낸다")
    void parentsDayOnlyFamily() {
        Map<Long, List<Occasion>> occasions = collector.collect(
                List.of(), Map.of(), List.of(), Optional.of(Holiday.PARENTS_DAY), PERSONAS, PERSONAS);

        assertThat(occasions.get(MEMBER_ID).getFirst().candidates()).containsExactly(MOM);
    }

    @Test
    @DisplayName("대상 페르소나가 없는 공휴일은 자리를 차지하지 않고, 다른 일도 없으면 그 회원은 빠진다")
    void holidayWithoutCandidatesIsSkipped() {
        Map<Long, List<AnniversaryPersona>> noFamily = Map.of(MEMBER_ID, List.of(ZENNAM), 2L, List.of(MOM));

        Map<Long, List<Occasion>> occasions = collector.collect(
                List.of(), Map.of(), List.of(undated(200L, null)), Optional.of(Holiday.PARENTS_DAY), noFamily, noFamily);

        assertThat(occasions.get(MEMBER_ID)).extracting(Occasion::type).containsExactly(OccasionType.UNDATED);
        assertThat(occasions.get(2L)).extracting(Occasion::type).containsExactly(OccasionType.HOLIDAY);

        Map<Long, List<Occasion>> onlyHoliday = collector.collect(
                List.of(), Map.of(), List.of(), Optional.of(Holiday.PARENTS_DAY), Map.of(),
                Map.of(MEMBER_ID, List.of(ZENNAM)));
        assertThat(onlyHoliday).doesNotContainKey(MEMBER_ID);
    }

    @Test
    @DisplayName("기억은 두 종류 모두 나에 대한 기억이면 모두, 특정 페르소나 기억이면 그 페르소나만 보낸다")
    void memoryCandidates() {
        Map<Long, List<Occasion>> occasions = collector.collect(
                List.of(dated(100L, null), dated(101L, MOM.id())), Map.of(),
                List.of(undated(200L, ZENNAM.id())), Optional.empty(), PERSONAS, PERSONAS);

        List<Occasion> memberOccasions = occasions.get(MEMBER_ID);
        assertThat(memberOccasions.get(0).candidates()).containsExactly(ZENNAM, MOM, TEAM_LEADER);
        assertThat(memberOccasions.get(1).candidates()).containsExactly(MOM);
        assertThat(memberOccasions.get(2).candidates()).containsExactly(ZENNAM);
    }

    @Test
    @DisplayName("공휴일만 있는 회원도 목록이 생기고, 공휴일이 없으면 기억 없는 회원은 빠진다")
    void holidayOnlyMember() {
        Map<Long, List<Occasion>> holiday = collector.collect(
                List.of(), Map.of(), List.of(), Optional.of(Holiday.CHRISTMAS), PERSONAS, PERSONAS);
        Map<Long, List<Occasion>> ordinaryDay = collector.collect(
                List.of(), Map.of(), List.of(), Optional.empty(), PERSONAS, PERSONAS);

        assertThat(holiday.get(MEMBER_ID)).extracting(Occasion::type).containsExactly(OccasionType.HOLIDAY);
        assertThat(ordinaryDay).isEmpty();
    }

    @Test
    @DisplayName("공휴일 후보는 기기 있는 회원 목록에서만 고른다. 기억만 있고 기기가 없는 회원은 기억만 남는다")
    void holidayOnlyForPushableMembers() {
        Map<Long, List<Occasion>> occasions = collector.collect(
                List.of(dated(100L, null)), Map.of(), List.of(), Optional.of(Holiday.CHRISTMAS), PERSONAS, Map.of());

        assertThat(occasions.get(MEMBER_ID)).extracting(Occasion::type).containsExactly(OccasionType.MEMORY);
    }

    @Test
    @DisplayName("본문은 종류에 맞는 문구를 보내는 페르소나 말투로 만든다")
    void contentByTypeAndTone() {
        Map<Long, List<Occasion>> occasions = collector.collect(
                List.of(), Map.of(), List.of(undated(200L, null)), Optional.of(Holiday.CHRISTMAS), PERSONAS, PERSONAS);

        List<PlannedNotification> morning = planner.plan(TODAY, NotificationSlot.MORNING, occasions);
        assertThat(morning).extracting(PlannedNotification::content)
                .containsExactly("메리 크리스마스! 🎅", "메리 크리스마스! 🎅", "메리 크리스마스예요! 🎅");

        List<PlannedNotification> afternoon = planner.plan(TODAY, NotificationSlot.AFTERNOON, occasions);
        assertThat(afternoon.getFirst().occasionKey()).isEqualTo("UNDATED:200:AFTERNOON");
        assertThat(afternoon.getFirst().memoryInfoId()).isEqualTo(200L);
        assertThat(morning.getFirst().memoryInfoId()).isNull();
    }

    private List<String> keysAt(Map<Long, List<Occasion>> occasions, NotificationSlot slot) {
        return planner.plan(TODAY, slot, occasions).stream().map(PlannedNotification::occasionKey).toList();
    }

    private AnniversaryTarget dated(Long memoryInfoId, Long personaId) {
        return new AnniversaryTarget(memoryInfoId * 10, memoryInfoId, MEMBER_ID, personaId, "제목", TODAY.minusYears(3));
    }

    private UndatedTarget undated(Long memoryInfoId, Long personaId) {
        return new UndatedTarget(memoryInfoId * 10, memoryInfoId, MEMBER_ID, personaId, LAST_YEAR);
    }
}
