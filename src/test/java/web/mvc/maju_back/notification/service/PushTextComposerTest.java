package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import web.mvc.maju_back.notification.ai.PushTextRequest;
import web.mvc.maju_back.notification.ai.PushTextWriter;

class PushTextComposerTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);
    private static final Long MEMBER_ID = 1L;
    private static final Long MOM = 11L;
    private static final Long FRIEND = 12L;
    private static final Instant START = Instant.parse("2026-12-25T00:00:00Z");

    private final PersonaToneReader toneReader = mock(PersonaToneReader.class);
    private final PushTextWriter writer = mock(PushTextWriter.class);
    private final Clock clock = Clock.fixed(START, ZoneOffset.UTC);
    private final PushTextComposer composer = new PushTextComposer(toneReader, writer, clock, true);

    @Test
    @DisplayName("스위치가 꺼져 있으면 계획을 그대로 두고 DB와 AI를 부르지 않는다")
    void disabledKeepsPlans() {
        PushTextComposer disabled = new PushTextComposer(toneReader, writer, clock, false);
        List<PlannedNotification> plans = List.of(holidayPlan(MOM));

        assertThat(disabled.compose(plans, NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS)))
                .isSameAs(plans);
        verifyNoInteractions(toneReader, writer);
    }

    @Test
    @DisplayName("새 계획이 없으면 DB와 AI를 부르지 않는다")
    void emptyPlans() {
        assertThat(composer.compose(List.of(), NotificationSlot.MORNING, Optional.empty())).isEmpty();
        verifyNoInteractions(toneReader, writer);
    }

    @Test
    @DisplayName("AI 문구가 오면 문구만 바꾸고 나머지 값은 그대로 둔다")
    void replacesOnlyContent() {
        givenTones(MOM);
        when(writer.write(any())).thenReturn(Optional.of("우리 딸, 메리 크리스마스!"));
        PlannedNotification plan = holidayPlan(MOM);

        List<PlannedNotification> composed =
                composer.compose(List.of(plan), NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS));

        assertThat(composed).containsExactly(new PlannedNotification(MEMBER_ID, null, MOM,
                "HOLIDAY:CHRISTMAS:MORNING", TODAY, "엄마", "우리 딸, 메리 크리스마스!"));
    }

    @Test
    @DisplayName("AI가 빈 값을 주면 고정 문구를 그대로 쓴다")
    void keepsFixedTextWhenAiFails() {
        givenTones(MOM);
        when(writer.write(any())).thenReturn(Optional.empty());
        PlannedNotification plan = holidayPlan(MOM);

        assertThat(composer.compose(List.of(plan), NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS)))
                .containsExactly(plan);
    }

    @Test
    @DisplayName("말투 정보가 없는 페르소나(그새 삭제됨)는 AI를 부르지 않고 고정 문구를 쓴다")
    void keepsFixedTextWithoutTone() {
        when(toneReader.read(anyCollection())).thenReturn(Map.of());
        PlannedNotification plan = holidayPlan(MOM);

        assertThat(composer.compose(List.of(plan), NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS)))
                .containsExactly(plan);
        verifyNoInteractions(writer);
    }

    @Test
    @DisplayName("연속으로 정해진 횟수만큼 실패하면 이번 실행의 나머지는 AI를 부르지 않는다")
    void stopsAfterConsecutiveFailures() {
        givenTones(MOM, FRIEND, 13L);
        when(writer.write(any())).thenReturn(Optional.empty());
        List<PlannedNotification> plans = List.of(holidayPlan(MOM), holidayPlan(FRIEND), holidayPlan(13L));

        assertThat(composer.compose(plans, NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS)))
                .isEqualTo(plans);
        verify(writer, times(PushTextComposer.MAX_CONSECUTIVE_FAILURES)).write(any());
    }

    @Test
    @DisplayName("말투 조회가 실패해도 예외를 던지지 않고 고정 문구를 그대로 쓴다")
    void keepsFixedTextWhenToneReadFails() {
        when(toneReader.read(anyCollection())).thenThrow(new IllegalStateException("조회 시간 초과"));
        List<PlannedNotification> plans = List.of(holidayPlan(MOM), holidayPlan(FRIEND));

        assertThat(composer.compose(plans, NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS)))
                .isEqualTo(plans);
        verifyNoInteractions(writer);
    }

    @Test
    @DisplayName("시간 예산이 남아 있으면 AI를 부르고, 예산이 다 되면 남은 계획은 고정 문구로 둔다")
    void stopsWhenTimeBudgetIsUsed() {
        givenTones(MOM, FRIEND, 13L);
        when(writer.write(any())).thenReturn(Optional.of("AI 문구"));
        Clock movingClock = mock(Clock.class);
        // 시작 시각을 잰 뒤, 계획마다 호출 전에 시계를 한 번씩 본다.
        when(movingClock.instant()).thenReturn(
                START,
                START,
                START.plus(PushTextComposer.AI_TIME_BUDGET).minusSeconds(1),
                START.plus(PushTextComposer.AI_TIME_BUDGET));
        PushTextComposer budgeted = new PushTextComposer(toneReader, writer, movingClock, true);
        List<PlannedNotification> plans = List.of(holidayPlan(MOM), holidayPlan(FRIEND), holidayPlan(13L));

        List<PlannedNotification> composed =
                budgeted.compose(plans, NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS));

        assertThat(composed).extracting(PlannedNotification::content)
                .containsExactly("AI 문구", "AI 문구", "메리 크리스마스!");
        verify(writer, times(2)).write(any());
    }

    @Test
    @DisplayName("예산 직전에 시작한 호출이 응답하지 않으면 남은 시간만 기다리고 고정 문구로 바꾼다")
    void stopsWaitingForSlowCallAtBudget() throws InterruptedException {
        givenTones(MOM, FRIEND);
        CountDownLatch neverAnswered = new CountDownLatch(1);
        when(writer.write(any())).thenAnswer(call -> {
            neverAnswered.await();
            return Optional.of("늦게 온 AI 문구");
        });
        Clock movingClock = mock(Clock.class);
        // 첫 호출 때 남은 시간은 50ms다. 그 뒤에는 예산이 다 된 시각을 돌려준다.
        when(movingClock.instant()).thenReturn(
                START,
                START.plus(PushTextComposer.AI_TIME_BUDGET).minusMillis(50),
                START.plus(PushTextComposer.AI_TIME_BUDGET));
        PushTextComposer budgeted = new PushTextComposer(toneReader, writer, movingClock, true);
        List<PlannedNotification> plans = List.of(holidayPlan(MOM), holidayPlan(FRIEND));

        try {
            List<PlannedNotification> composed = assertTimeoutPreemptively(Duration.ofSeconds(5), () ->
                    budgeted.compose(plans, NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS)));

            assertThat(composed).isEqualTo(plans);
            verify(writer, times(1)).write(any());
        } finally {
            neverAnswered.countDown();
        }
    }

    @Test
    @DisplayName("writer가 예외를 던져도 그 계획만 고정 문구로 두고 다음 계획은 계속 AI를 부른다")
    void keepsGoingWhenWriterThrows() {
        givenTones(MOM, FRIEND);
        when(writer.write(any()))
                .thenThrow(new IllegalStateException("응답 형식 오류"))
                .thenReturn(Optional.of("AI 문구"));
        List<PlannedNotification> plans = List.of(holidayPlan(MOM), holidayPlan(FRIEND));

        List<PlannedNotification> composed =
                composer.compose(plans, NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS));

        assertThat(composed).extracting(PlannedNotification::content)
                .containsExactly("메리 크리스마스!", "AI 문구");
    }

    @Test
    @DisplayName("모르는 발송 키가 섞여 있어도 예외 없이 그 계획만 고정 문구로 두고 나머지는 계속한다")
    void keepsGoingWithUnknownKey() {
        givenTones(MOM, FRIEND);
        when(writer.write(any())).thenReturn(Optional.of("AI 문구"));
        PlannedNotification unknown = new PlannedNotification(
                MEMBER_ID, null, MOM, "UNKNOWN", TODAY, "엄마", "고정 문구");
        List<PlannedNotification> plans = List.of(unknown, holidayPlan(FRIEND));

        List<PlannedNotification> composed =
                composer.compose(plans, NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS));

        assertThat(composed).extracting(PlannedNotification::content).containsExactly("고정 문구", "AI 문구");
    }

    @Test
    @DisplayName("성공하면 실패 횟수를 다시 센다")
    void successResetsFailures() {
        givenTones(MOM, FRIEND, 13L);
        when(writer.write(any())).thenReturn(Optional.empty(), Optional.of("AI 문구"), Optional.empty());
        List<PlannedNotification> plans = List.of(holidayPlan(MOM), holidayPlan(FRIEND), holidayPlan(13L));

        List<PlannedNotification> composed =
                composer.compose(plans, NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS));

        assertThat(composed).extracting(PlannedNotification::content)
                .containsExactly("메리 크리스마스!", "AI 문구", "메리 크리스마스!");
        verify(writer, times(3)).write(any());
    }

    @Test
    @DisplayName("공휴일은 한국어 이름, 시간대는 아침·오후·저녁, 전할 내용은 고정 문구로 넘긴다")
    void passesKoreanLabels() {
        givenTones(MOM);
        when(writer.write(any())).thenReturn(Optional.of("AI 문구"));

        composer.compose(List.of(holidayPlan(MOM)), NotificationSlot.MORNING, Optional.of(Holiday.CHRISTMAS));

        PushTextRequest request = captureRequest();
        assertThat(request.occasion()).isEqualTo("크리스마스");
        assertThat(request.slot()).isEqualTo("아침");
        assertThat(request.baseText()).isEqualTo("메리 크리스마스!");
        assertThat(request.userCallName()).isEqualTo("호칭" + MOM);
    }

    @Test
    @DisplayName("기억 알림은 기억 제목 없이 어떤 날인지만 넘긴다")
    void memoryLabelHasNoTitle() {
        givenTones(MOM);
        when(writer.write(any())).thenReturn(Optional.of("AI 문구"));
        PlannedNotification memory = new PlannedNotification(
                MEMBER_ID, 100L, MOM, "MEMORY:100:EVENING", TODAY, "엄마", "오늘 하루 행복했길 바라.");
        PlannedNotification undated = new PlannedNotification(
                MEMBER_ID, 200L, MOM, "UNDATED:200:EVENING", TODAY, "엄마", "그때 이야기 다시 꺼내 볼래?");

        composer.compose(List.of(memory, undated), NotificationSlot.EVENING, Optional.empty());

        ArgumentCaptor<PushTextRequest> requests = ArgumentCaptor.forClass(PushTextRequest.class);
        verify(writer, times(2)).write(requests.capture());
        assertThat(requests.getAllValues()).extracting(PushTextRequest::occasion)
                .containsExactly("사용자와 함께한 기억이 있는 날", "사용자가 예전에 기억을 남겨 둔 날");
        assertThat(requests.getAllValues()).extracting(PushTextRequest::slot).containsOnly("저녁");
    }

    @Test
    @DisplayName("같은 페르소나 계획이 여러 개여도 말투 정보는 한 번에 한 번만 읽는다")
    void readsTonesOnce() {
        givenTones(MOM);
        when(writer.write(any())).thenReturn(Optional.of("AI 문구"));

        composer.compose(List.of(holidayPlan(MOM), holidayPlan(MOM)), NotificationSlot.MORNING,
                Optional.of(Holiday.CHRISTMAS));

        verify(toneReader, times(1)).read(Set.of(MOM));
    }

    private void givenTones(Long... personaIds) {
        Map<Long, PersonaTone> tones = new HashMap<>();
        for (Long id : personaIds) {
            tones.put(id, new PersonaTone(id, "이름" + id, "호칭" + id, "가족", null, "반말", null, null));
        }
        when(toneReader.read(anyCollection())).thenReturn(tones);
    }

    private PlannedNotification holidayPlan(Long personaId) {
        return new PlannedNotification(
                MEMBER_ID, null, personaId, "HOLIDAY:CHRISTMAS:MORNING", TODAY, "엄마", "메리 크리스마스!");
    }

    private PushTextRequest captureRequest() {
        ArgumentCaptor<PushTextRequest> request = ArgumentCaptor.forClass(PushTextRequest.class);
        verify(writer).write(request.capture());
        return request.getValue();
    }
}
