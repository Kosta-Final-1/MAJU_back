package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import web.mvc.maju_back.chat.dto.ChatRoomCreateResponse;
import web.mvc.maju_back.chat.service.ChatRoomService;
import web.mvc.maju_back.notification.repository.AnniversaryQueryRepository;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;

class AnniversaryNotificationServiceTest {

    // 한국 시각 2026-03-15 09:00(UTC 00:00)이다. 아침 시간대다.
    private static final Instant MORNING_KST = Instant.parse("2026-03-15T00:00:00Z");
    private static final Long MEMBER_ID = 1L;
    private static final Long MEMORY_ID = 100L;

    private final AnniversaryQueryRepository queryRepository = mock(AnniversaryQueryRepository.class);
    private final NotificationDeliveryStore deliveryStore = mock(NotificationDeliveryStore.class);
    private final ChatRoomService chatRoomService = mock(ChatRoomService.class);
    private final PushSender pushSender = mock(PushSender.class);

    @BeforeEach
    void setUp() {
        when(queryRepository.findCategories(anyCollection())).thenReturn(List.<Object[]>of(new Object[]{MEMORY_ID, "기념"}));
        when(queryRepository.findActivePersonas(anyCollection())).thenReturn(List.of(
                new Object[]{MEMBER_ID, 10L, "젠남"},
                new Object[]{MEMBER_ID, 11L, "엄마"}));
        when(chatRoomService.create(eq(MEMBER_ID), any()))
                .thenAnswer(call -> new ChatRoomCreateResponse("7" + call.getArgument(1), call.getArgument(1).toString(), false));
    }

    @Test
    @DisplayName("오늘 기념일을 찾아 페르소나 이름으로 보내고, 채팅방 링크를 붙이고, 보냄 표시를 한다")
    void sendsAndMarksSent() {
        givenMyDayToday();
        when(deliveryStore.claim(any())).thenReturn(Optional.of(1L), Optional.of(2L));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);

        int sent = service(MORNING_KST).sendCurrentSlot();

        assertThat(sent).isEqualTo(2);
        ArgumentCaptor<PushMessage> messages = ArgumentCaptor.forClass(PushMessage.class);
        verify(pushSender, times(2)).sendToMember(eq(MEMBER_ID), messages.capture());
        assertThat(messages.getAllValues()).extracting(PushMessage::title).containsExactly("젠남", "엄마");
        assertThat(messages.getAllValues()).extracting(PushMessage::link).containsExactly(
                "https://majuhada.xyz/chat-rooms/710", "https://majuhada.xyz/chat-rooms/711");
        assertThat(messages.getAllValues()).extracting(PushMessage::body).doesNotContain("제목");
        verify(deliveryStore).markSent(1L, MORNING_KST);
        verify(deliveryStore).markSent(2L, MORNING_KST);
    }

    @Test
    @DisplayName("오늘 날짜는 한국 날짜로 보고, 윤년이 아닌 2월 28일에는 29일 기념일도 찾는다")
    void usesKoreanDate() {
        // UTC로는 2월 27일 15시지만 한국은 2월 28일 0시다.
        Instant kstFeb28 = Instant.parse("2027-02-27T15:00:00Z");
        when(queryRepository.findTargets(anyInt(), anyCollection(), anyCollection())).thenReturn(List.of());

        service(kstFeb28).sendCurrentSlot();

        verify(queryRepository).findTargets(2, List.of(28, 29), AnniversaryNotificationService.EXCLUDED_CATEGORIES);
    }

    @Test
    @DisplayName("이미 보낸 알림은 채팅방도 FCM도 부르지 않고 건너뛴다")
    void skipsAlreadySent() {
        givenMyDayToday();
        when(deliveryStore.claim(any())).thenReturn(Optional.empty());

        assertThat(service(MORNING_KST).sendCurrentSlot()).isZero();

        verify(chatRoomService, never()).create(any(), any());
        verify(pushSender, never()).sendToMember(any(), any());
    }

    @Test
    @DisplayName("받을 기기가 없으면 보냄 표시를 하지 않아 다음 정각에 다시 시도한다")
    void doesNotMarkWithoutDevices() {
        givenMyDayToday();
        when(deliveryStore.claim(any())).thenReturn(Optional.of(1L), Optional.of(2L));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0);

        assertThat(service(MORNING_KST).sendCurrentSlot()).isZero();

        verify(deliveryStore, never()).markSent(any(), any());
    }

    @Test
    @DisplayName("한 건에서 오류가 나도 나머지는 계속 보낸다")
    void continuesAfterOneFailure() {
        givenMyDayToday();
        when(deliveryStore.claim(any())).thenReturn(Optional.of(1L), Optional.of(2L));
        when(chatRoomService.create(MEMBER_ID, 10L)).thenThrow(new PersonaNotFoundException());
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(1);

        verify(deliveryStore, never()).markSent(eq(1L), any());
        verify(deliveryStore).markSent(2L, MORNING_KST);
    }

    @Test
    @DisplayName("같은 시간대에 이미 다른 기념일 알림을 정해 둔 회원에게는 새 기념일을 보내지 않는다")
    void keepsFirstAnniversaryOfSlot() {
        givenMyDayToday();
        when(deliveryStore.slotPlansByMember(LocalDate.of(2026, 3, 15), NotificationSlot.MORNING))
                .thenReturn(Map.of(MEMBER_ID, Set.of("MEMORY:999:MORNING#10")));

        assertThat(service(MORNING_KST).sendCurrentSlot()).isZero();

        verify(deliveryStore, never()).claim(any());
    }

    @Test
    @DisplayName("아침에 처음 정해 둔 페르소나들은 그대로 다시 보낼 수 있고, 나중에 생긴 페르소나는 그 시간대에 보내지 않는다")
    void morningKeepsFirstPlannedPersonas() {
        givenMyDayToday();
        when(deliveryStore.slotPlansByMember(LocalDate.of(2026, 3, 15), NotificationSlot.MORNING))
                .thenReturn(Map.of(MEMBER_ID, Set.of("MEMORY:100:MORNING#10")));
        when(deliveryStore.claim(any())).thenReturn(Optional.of(1L));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(1);

        ArgumentCaptor<PlannedNotification> claimed = ArgumentCaptor.forClass(PlannedNotification.class);
        verify(deliveryStore).claim(claimed.capture());
        assertThat(claimed.getValue().personaId()).isEqualTo(10L);
    }

    @Test
    @DisplayName("아침 첫 실행에서는 여러 페르소나가 모두 보낸다")
    void morningFirstRunSendsFromAll() {
        givenMyDayToday();
        when(deliveryStore.claim(any())).thenReturn(Optional.of(1L), Optional.of(2L));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(2);

        verify(deliveryStore, times(2)).claim(any());
    }

    @Test
    @DisplayName("오후에 처음 보낸 페르소나가 비활성화돼 후보가 바뀌어도, 다른 페르소나가 대신 보내지 않는다")
    void afternoonDoesNotSwitchPersona() {
        // 한국 시각 14시, 오후 시간대다. 지금 후보는 젠남(10)·엄마(11)이고 규칙상 젠남이 뽑힌다.
        Instant afternoonKst = Instant.parse("2026-03-15T05:00:00Z");
        givenMyDayToday();
        // 이 시간대에 처음 정한 알림은 다른 페르소나(12번, 지금은 비활성화되어 후보에 없음)였다.
        when(deliveryStore.slotPlansByMember(LocalDate.of(2026, 3, 15), NotificationSlot.AFTERNOON))
                .thenReturn(Map.of(MEMBER_ID, Set.of("MEMORY:100:AFTERNOON#12")));

        assertThat(service(afternoonKst).sendCurrentSlot()).isZero();

        verify(deliveryStore, never()).claim(any());
        verify(pushSender, never()).sendToMember(any(), any());
    }

    @Test
    @DisplayName("대상을 찾은 뒤 카테고리가 비밀로 바뀌었으면 새로 읽은 카테고리로 한 번 더 걸러 보내지 않는다")
    void rechecksExcludedCategories() {
        givenMyDayToday();
        when(queryRepository.findCategories(anyCollection()))
                .thenReturn(List.<Object[]>of(new Object[]{MEMORY_ID, "기념"}, new Object[]{MEMORY_ID, "비밀"}));

        assertThat(service(MORNING_KST).sendCurrentSlot()).isZero();

        verify(deliveryStore, never()).claim(any());
        verify(pushSender, never()).sendToMember(any(), any());
    }

    @Test
    @DisplayName("푸시는 나갔는데 보냄 표시 저장이 실패해도 보낸 것으로 세고 다음 건을 계속 보낸다")
    void markSentFailureStillCountsAsSent() {
        givenMyDayToday();
        when(deliveryStore.claim(any())).thenReturn(Optional.of(1L), Optional.of(2L));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);
        doThrow(new IllegalStateException("db down")).when(deliveryStore).markSent(eq(1L), any());

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(2);

        verify(deliveryStore).markSent(2L, MORNING_KST);
    }

    @Test
    @DisplayName("오늘 기념일이 없으면 아무것도 하지 않는다")
    void nothingToday() {
        when(queryRepository.findTargets(anyInt(), anyCollection(), anyCollection())).thenReturn(List.of());

        assertThat(service(MORNING_KST).sendCurrentSlot()).isZero();

        verify(deliveryStore, never()).claim(any());
    }

    // "나의 날"이라 페르소나 두 명(젠남, 엄마)이 아침에 모두 보낸다.
    private void givenMyDayToday() {
        when(queryRepository.findTargets(anyInt(), anyCollection(), anyCollection())).thenReturn(List.of(
                new AnniversaryTarget(1000L, MEMORY_ID, MEMBER_ID, null, "제목", LocalDate.of(2020, 3, 15))));
    }

    private AnniversaryNotificationService service(Instant now) {
        return new AnniversaryNotificationService(
                queryRepository,
                new AnniversaryPlanner(new AnniversaryMessages()),
                deliveryStore,
                chatRoomService,
                pushSender,
                Clock.fixed(now, ZoneOffset.UTC),
                14,
                20,
                "https://majuhada.xyz");
    }
}
