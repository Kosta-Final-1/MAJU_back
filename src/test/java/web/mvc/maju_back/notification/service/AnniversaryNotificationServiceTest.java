package web.mvc.maju_back.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import web.mvc.maju_back.chat.dto.ChatRoomCreateResponse;
import web.mvc.maju_back.chat.service.ChatRoomService;
import web.mvc.maju_back.common.config.JpaAuditingConfig;
import web.mvc.maju_back.notification.ai.PushTextRequest;
import web.mvc.maju_back.notification.ai.PushTextWriter;
import web.mvc.maju_back.notification.domain.NotificationDelivery;
import web.mvc.maju_back.notification.repository.AnniversaryQueryRepository;
import web.mvc.maju_back.notification.repository.NotificationDeliveryRepository;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;

/**
 * 발송 계획표(notification_deliveries)는 실제 DB(H2)에 쓰고, 기억 조회·채팅방·FCM은 가짜로 바꿔 흐름을 확인한다.
 * 정각마다 실행되는 상황을 sendCurrentSlot()을 여러 번 불러 흉내 낸다.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
@Import(JpaAuditingConfig.class)
class AnniversaryNotificationServiceTest {

    // 한국 시각 2026-03-15 09:00(UTC 00:00)은 아침, 14:00(UTC 05:00)은 오후다.
    private static final Instant MORNING_KST = Instant.parse("2026-03-15T00:00:00Z");
    private static final Instant NEXT_MORNING_HOUR_KST = Instant.parse("2026-03-15T01:00:00Z");
    private static final Instant AFTERNOON_KST = Instant.parse("2026-03-15T05:00:00Z");
    private static final Instant NEXT_AFTERNOON_HOUR_KST = Instant.parse("2026-03-15T06:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 3, 15);
    private static final Long MEMBER_ID = 1L;
    private static final Long ZENNAM = 10L;
    private static final Long MOM = 11L;
    // 한국 시각 2026-12-25 09:00과 14:00, 그 다음 정각이다. 크리스마스다.
    private static final Instant CHRISTMAS_MORNING_KST = Instant.parse("2026-12-25T00:00:00Z");
    private static final Instant CHRISTMAS_AFTERNOON_KST = Instant.parse("2026-12-25T05:00:00Z");
    private static final Instant CHRISTMAS_NEXT_AFTERNOON_HOUR_KST = Instant.parse("2026-12-25T06:00:00Z");
    // 한국 시각 2026-05-08 09:00과 10:00이다. 어버이날이다.
    private static final Instant PARENTS_DAY_MORNING_KST = Instant.parse("2026-05-08T00:00:00Z");
    private static final Instant PARENTS_DAY_NEXT_MORNING_HOUR_KST = Instant.parse("2026-05-08T01:00:00Z");

    @Autowired
    private NotificationDeliveryRepository deliveryRepository;

    private final AnniversaryQueryRepository queryRepository = mock(AnniversaryQueryRepository.class);
    private final ChatRoomService chatRoomService = mock(ChatRoomService.class);
    private final PushSender pushSender = mock(PushSender.class);
    private NotificationDeliveryStore deliveryStore;
    // 기본은 AI 문구를 끈 진짜 composer라서, 기존 테스트는 고정 문구 그대로 확인한다.
    private PushTextComposer composer =
            new PushTextComposer(mock(PersonaToneReader.class), mock(PushTextWriter.class), Clock.systemUTC(), false);

    @BeforeEach
    void setUp() {
        // 보냄 표시 실패를 흉내 낼 수 있게 실제 저장소를 감싸서 쓴다.
        deliveryStore = spy(new NotificationDeliveryStore(deliveryRepository));
        givenActivePersonas(ZENNAM, MOM);
        givenCategories();
        when(chatRoomService.create(eq(MEMBER_ID), any()))
                .thenAnswer(call -> new ChatRoomCreateResponse("7" + call.getArgument(1), call.getArgument(1).toString(), false));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);
    }

    @Test
    @DisplayName("나의 날 아침: 계획을 모두 저장한 뒤 페르소나 이름과 채팅방 링크로 보내고 보냄 표시를 한다")
    void sendsMorningFromAllPersonas() {
        givenTodayMemories(myDay(100L));

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(2);

        ArgumentCaptor<PushMessage> messages = ArgumentCaptor.forClass(PushMessage.class);
        verify(pushSender, times(2)).sendToMember(eq(MEMBER_ID), messages.capture());
        assertThat(messages.getAllValues()).extracting(PushMessage::title).containsExactly("젠남", "엄마");
        assertThat(messages.getAllValues()).extracting(PushMessage::link).containsExactly(
                "https://majuhada.xyz/chat-rooms/710", "https://majuhada.xyz/chat-rooms/711");
        assertThat(messages.getAllValues()).extracting(PushMessage::body).doesNotContain("제목");
        assertThat(deliveryRepository.findAll()).allSatisfy(delivery ->
                assertThat(delivery.getSentAt()).isEqualTo(MORNING_KST));
    }

    @Test
    @DisplayName("AI 문구를 켜면 페르소나 말투 문구로 저장해 보내고, 다음 정각 재시도 때는 AI를 다시 부르지 않는다")
    void sendsAiTextAndRetriesWithoutAi() {
        givenTodayMemories(myDay(100L));
        PersonaToneReader toneReader = mock(PersonaToneReader.class);
        PushTextWriter writer = mock(PushTextWriter.class);
        when(toneReader.read(anyCollection())).thenReturn(Map.of(
                ZENNAM, new PersonaTone(ZENNAM, "젠남", "누나", "가족", null, "반말", null, null),
                MOM, new PersonaTone(MOM, "엄마", "딸", "가족", null, "반말", null, null)));
        when(writer.write(any())).thenAnswer(call ->
                Optional.of("AI 문구 " + call.<PushTextRequest>getArgument(0).personaId()));
        composer = new PushTextComposer(toneReader, writer, Clock.systemUTC(), true);
        // 첫 실행은 기기 발송이 모두 실패해 못 보낸 채로 남는다.
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0);
        service(MORNING_KST).sendCurrentSlot();

        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);
        assertThat(service(NEXT_MORNING_HOUR_KST).sendCurrentSlot()).isEqualTo(2);

        ArgumentCaptor<PushMessage> messages = ArgumentCaptor.forClass(PushMessage.class);
        verify(pushSender, times(4)).sendToMember(eq(MEMBER_ID), messages.capture());
        assertThat(messages.getAllValues()).extracting(PushMessage::body)
                .containsExactly("AI 문구 10", "AI 문구 11", "AI 문구 10", "AI 문구 11");
        verify(writer, times(2)).write(any());
    }

    @Test
    @DisplayName("AI가 응답하지 않아도 시간 예산이 지나면 고정 문구로 저장하고 바로 보낸다")
    void sendsFixedTextWhenAiHangs() throws Throwable {
        givenTodayMemories(myDay(100L));
        PersonaToneReader toneReader = mock(PersonaToneReader.class);
        PushTextWriter writer = mock(PushTextWriter.class);
        when(toneReader.read(anyCollection())).thenReturn(Map.of(
                ZENNAM, new PersonaTone(ZENNAM, "젠남", "누나", "가족", null, "반말", null, null),
                MOM, new PersonaTone(MOM, "엄마", "딸", "가족", null, "반말", null, null)));
        CountDownLatch neverAnswered = new CountDownLatch(1);
        when(writer.write(any())).thenAnswer(call -> {
            neverAnswered.await();
            return Optional.of("늦게 온 AI 문구");
        });
        // 첫 호출 때 남은 예산은 50ms다. 그 뒤로는 예산이 다 된 시각이다.
        Clock composerClock = mock(Clock.class);
        when(composerClock.instant()).thenReturn(
                MORNING_KST,
                MORNING_KST.plus(PushTextComposer.AI_TIME_BUDGET).minusMillis(50),
                MORNING_KST.plus(PushTextComposer.AI_TIME_BUDGET));
        composer = new PushTextComposer(toneReader, writer, composerClock, true);
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);

        try {
            int sent = assertTimeout(Duration.ofSeconds(5), () -> service(MORNING_KST).sendCurrentSlot());

            assertThat(sent).isEqualTo(2);
            ArgumentCaptor<PushMessage> messages = ArgumentCaptor.forClass(PushMessage.class);
            verify(pushSender, times(2)).sendToMember(eq(MEMBER_ID), messages.capture());
            assertThat(messages.getAllValues()).extracting(PushMessage::body)
                    .doesNotContain("늦게 온 AI 문구");
            verify(writer, times(1)).write(any());
        } finally {
            neverAnswered.countDown();
        }
    }

    @Test
    @DisplayName("이미 보낸 알림은 다음 정각에 다시 보내지 않는다")
    void doesNotResendSent() {
        givenTodayMemories(myDay(100L));
        service(MORNING_KST).sendCurrentSlot();

        assertThat(service(NEXT_MORNING_HOUR_KST).sendCurrentSlot()).isZero();

        assertThat(deliveryRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("아침 발송이 중간에 끊겨도 저장된 계획이 남아, 다음 정각에 못 보낸 페르소나만 보낸다")
    void morningResumesFromSavedPlan() {
        givenTodayMemories(myDay(100L));
        // 엄마 알림을 보낼 때 오류가 나 첫 실행이 중간에 끊긴 상황이다.
        when(chatRoomService.create(MEMBER_ID, MOM)).thenThrow(new IllegalStateException("중단"))
                .thenReturn(new ChatRoomCreateResponse("711", "11", false));

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(1);
        assertThat(service(NEXT_MORNING_HOUR_KST).sendCurrentSlot()).isEqualTo(1);

        assertThat(sentPersonas()).containsExactlyInAnyOrder(ZENNAM, MOM);
        assertThat(deliveryRepository.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("오후에 B를 정했다가 못 보낸 뒤 A가 지워져도, 다시 계산한 C가 아니라 저장된 B를 다시 보낸다")
    void retriesSavedPlanEvenIfTargetsChange() {
        // A, B, C 세 기념일이면 오후는 두 번째인 B다.
        givenTodayMemories(personaMemory(100L, ZENNAM), personaMemory(200L, ZENNAM), personaMemory(300L, ZENNAM));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0, 1);
        assertThat(service(AFTERNOON_KST).sendCurrentSlot()).isZero();

        // A가 지워져 [B, C]가 되면 다시 계산한 오후는 C지만, 저장된 계획 B를 보내야 한다.
        givenTodayMemories(personaMemory(200L, ZENNAM), personaMemory(300L, ZENNAM));
        assertThat(service(NEXT_AFTERNOON_HOUR_KST).sendCurrentSlot()).isEqualTo(1);

        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getOccasionKey)
                .containsExactly("MEMORY:200:AFTERNOON");
    }

    @Test
    @DisplayName("저장된 계획의 기억이 지워졌으면 보내지 않고 다른 기념일로 대체하지도 않는다")
    void skipsDeletedMemoryWithoutReplacing() {
        givenTodayMemories(personaMemory(100L, ZENNAM), personaMemory(200L, ZENNAM));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0);
        service(MORNING_KST).sendCurrentSlot();

        givenTodayMemories(personaMemory(200L, ZENNAM));
        assertThat(service(NEXT_MORNING_HOUR_KST).sendCurrentSlot()).isZero();

        verify(pushSender, times(1)).sendToMember(eq(MEMBER_ID), any());
        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getOccasionKey)
                .containsExactly("MEMORY:100:MORNING");
    }

    @Test
    @DisplayName("오후에 정한 페르소나가 비활성화되면 보내지 않고 다른 페르소나로 대체하지도 않는다")
    void skipsInactivePersonaWithoutReplacing() {
        givenTodayMemories(myDay(100L));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0);
        service(AFTERNOON_KST).sendCurrentSlot();
        Long plannedPersona = deliveryRepository.findAll().getFirst().getPersonaId();

        Long other = plannedPersona.equals(ZENNAM) ? MOM : ZENNAM;
        givenActivePersonas(other);
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);
        assertThat(service(NEXT_AFTERNOON_HOUR_KST).sendCurrentSlot()).isZero();

        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getPersonaId)
                .containsExactly(plannedPersona);
    }

    @Test
    @DisplayName("기억의 연결이 젠남에서 엄마로 바뀌면, 젠남 계획은 재시도하지 않고 엄마로 대체하지도 않는다")
    void skipsWhenMemoryIsRelinkedToOtherPersona() {
        givenTodayMemories(personaMemory(100L, ZENNAM));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0);
        service(MORNING_KST).sendCurrentSlot();

        // 기억 수정으로 연결 대상이 엄마로 바뀌었다. 젠남·엄마 모두 ACTIVE이고 기억도 남아 있다.
        givenTodayMemories(personaMemory(100L, MOM));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);
        assertThat(service(NEXT_MORNING_HOUR_KST).sendCurrentSlot()).isZero();

        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getPersonaId).containsExactly(ZENNAM);
        assertThat(sentPersonas()).isEmpty();
    }

    @Test
    @DisplayName("나의 날이면 계획한 페르소나가 ACTIVE인 한 다시 보낸다")
    void myDayRetriesForActivePersona() {
        givenTodayMemories(myDay(100L));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0, 0, 1, 1);
        service(MORNING_KST).sendCurrentSlot();

        assertThat(service(NEXT_MORNING_HOUR_KST).sendCurrentSlot()).isEqualTo(2);

        assertThat(sentPersonas()).containsExactlyInAnyOrder(ZENNAM, MOM);
    }

    @Test
    @DisplayName("받을 기기가 없으면 보냄 표시를 하지 않아 다음 정각에 다시 보낸다")
    void retriesWithoutDevices() {
        givenTodayMemories(personaMemory(100L, ZENNAM));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0, 1);

        assertThat(service(MORNING_KST).sendCurrentSlot()).isZero();
        assertThat(service(NEXT_MORNING_HOUR_KST).sendCurrentSlot()).isEqualTo(1);
    }

    @Test
    @DisplayName("대상을 찾은 뒤 카테고리가 비밀로 바뀌었으면 새로 읽은 카테고리로 한 번 더 걸러 계획하지 않는다")
    void rechecksExcludedCategories() {
        givenTodayMemories(personaMemory(100L, ZENNAM));
        givenCategories(new Object[]{100L, "기념"}, new Object[]{100L, "비밀"});

        assertThat(service(MORNING_KST).sendCurrentSlot()).isZero();

        assertThat(deliveryRepository.count()).isZero();
    }

    @Test
    @DisplayName("푸시는 나갔는데 보냄 표시 저장이 실패해도 보낸 것으로 세고 다음 건을 계속 보낸다")
    void markSentFailureStillCountsAsSent() {
        givenTodayMemories(myDay(100L));
        doThrow(new IllegalStateException("db down")).doCallRealMethod()
                .when(deliveryStore).markSent(anyLong(), any());

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(2);
    }

    @Test
    @DisplayName("오늘 날짜는 한국 날짜로 보고, 윤년이 아닌 2월 28일에는 29일 기념일도 찾는다")
    void usesKoreanDate() {
        // UTC로는 2월 27일 15시지만 한국은 2월 28일 0시다.
        when(queryRepository.findTargets(anyInt(), anyCollection(), anyCollection())).thenReturn(List.of());

        service(Instant.parse("2027-02-27T15:00:00Z")).sendCurrentSlot();

        verify(queryRepository).findTargets(2, List.of(28, 29), TodayOccasionReader.EXCLUDED_CATEGORIES);
    }

    @Test
    @DisplayName("한 건에서 오류가 나도 나머지는 계속 보낸다")
    void continuesAfterOneFailure() {
        givenTodayMemories(myDay(100L));
        when(chatRoomService.create(MEMBER_ID, ZENNAM)).thenThrow(new PersonaNotFoundException());

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(1);

        assertThat(sentPersonas()).containsExactly(MOM);
    }

    @Test
    @DisplayName("크리스마스 아침: 기억이 없어도 기기 있는 회원의 페르소나 모두가 공휴일 알림을 보낸다")
    void christmasMorningSendsFromPushablePersonas() {
        givenPushablePersonas(persona(ZENNAM, "젠남", "회사 동료"), persona(MOM, "엄마", "가족"));

        assertThat(service(CHRISTMAS_MORNING_KST).sendCurrentSlot()).isEqualTo(2);

        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getOccasionKey)
                .containsOnly("HOLIDAY:CHRISTMAS:MORNING");
        assertThat(sentPersonas()).containsExactlyInAnyOrder(ZENNAM, MOM);
    }

    @Test
    @DisplayName("어버이날에는 관계에 가족이 있는 페르소나만 보낸다")
    void parentsDayOnlyFamily() {
        givenPushablePersonas(persona(ZENNAM, "젠남", "회사 동료"), persona(MOM, "엄마", "친구, 가족"));

        assertThat(service(PARENTS_DAY_MORNING_KST).sendCurrentSlot()).isEqualTo(1);

        assertThat(sentPersonas()).containsExactly(MOM);
    }

    @Test
    @DisplayName("날짜 없는 기억은 남긴 시각을 한국 날짜로 바꿔 오늘인 것만 보낸다")
    void undatedUsesKoreanDate() {
        // 한국 3월 15일 0시 30분에 남긴 기억은 보내고, UTC로만 3월 15일(한국 3월 16일)인 기억은 보내지 않는다.
        givenUndatedMemories(
                undated(300L, null, Instant.parse("2025-03-14T15:30:00Z")),
                undated(301L, null, Instant.parse("2025-03-15T15:30:00Z")));

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(2);

        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getOccasionKey)
                .containsOnly("UNDATED:300:MORNING");
    }

    @Test
    @DisplayName("기억과 공휴일이 같은 날이면 아침은 기억, 오후는 공휴일을 보낸다")
    void datedMemoryComesBeforeHoliday() {
        givenTodayMemories(personaMemory(100L, ZENNAM));
        givenPushablePersonas(persona(ZENNAM, "젠남", "회사 동료"), persona(MOM, "엄마", "가족"));

        service(CHRISTMAS_MORNING_KST).sendCurrentSlot();
        service(CHRISTMAS_AFTERNOON_KST).sendCurrentSlot();

        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getOccasionKey)
                .containsExactly("MEMORY:100:MORNING", "HOLIDAY:CHRISTMAS:AFTERNOON");
    }

    @Test
    @DisplayName("기억만 있고 기기가 없는 회원에게는 크리스마스여도 공휴일 계획을 만들지 않고, 그 페르소나들의 채팅방도 만들지 않는다")
    void noHolidayPlanForMemberWithoutDevice() {
        givenTodayMemories(personaMemory(100L, ZENNAM));
        givenPushablePersonas();
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0);

        service(CHRISTMAS_MORNING_KST).sendCurrentSlot();
        service(CHRISTMAS_AFTERNOON_KST).sendCurrentSlot();

        // 공휴일 자리가 없으니 아침·오후 모두 기억 알림이다.
        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getOccasionKey)
                .containsExactly("MEMORY:100:MORNING", "MEMORY:100:AFTERNOON");
        verify(chatRoomService, never()).create(MEMBER_ID, MOM);
    }

    @Test
    @DisplayName("공휴일 알림을 정한 페르소나가 비활성화되면 재시도하지 않고 다른 페르소나로 대체하지도 않는다")
    void holidayRetrySkipsInactivePersona() {
        givenPushablePersonas(persona(ZENNAM, "젠남", "회사 동료"), persona(MOM, "엄마", "가족"));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0);
        service(CHRISTMAS_AFTERNOON_KST).sendCurrentSlot();
        Long plannedPersona = deliveryRepository.findAll().getFirst().getPersonaId();

        Long other = plannedPersona.equals(ZENNAM) ? MOM : ZENNAM;
        givenPushablePersonas(persona(other, "남은 페르소나", "가족"));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);
        assertThat(service(CHRISTMAS_NEXT_AFTERNOON_HOUR_KST).sendCurrentSlot()).isZero();

        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getPersonaId)
                .containsExactly(plannedPersona);
    }

    @Test
    @DisplayName("어버이날 계획 뒤 관계에서 가족이 빠지면 재시도하지 않는다")
    void parentsDayRetrySkipsWhenFamilyRemoved() {
        givenPushablePersonas(persona(MOM, "엄마", "가족"));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0);
        service(PARENTS_DAY_MORNING_KST).sendCurrentSlot();

        givenPushablePersonas(persona(MOM, "엄마", "친구"));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);
        assertThat(service(PARENTS_DAY_NEXT_MORNING_HOUR_KST).sendCurrentSlot()).isZero();

        assertThat(sentPersonas()).isEmpty();
    }

    @Test
    @DisplayName("날짜 없는 기억이 계획 뒤 지워지면 재시도하지 않는다")
    void undatedRetrySkipsDeletedMemory() {
        givenUndatedMemories(undated(300L, ZENNAM, Instant.parse("2025-03-15T03:00:00Z")));
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(0);
        service(MORNING_KST).sendCurrentSlot();

        givenUndatedMemories();
        when(pushSender.sendToMember(eq(MEMBER_ID), any())).thenReturn(1);
        assertThat(service(NEXT_MORNING_HOUR_KST).sendCurrentSlot()).isZero();

        assertThat(deliveryRepository.findAll()).extracting(NotificationDelivery::getOccasionKey)
                .containsExactly("UNDATED:300:MORNING");
    }

    @Test
    @DisplayName("모르는 종류의 키는 보내지 않고, 다른 알림은 계속 보낸다")
    void skipsUnknownKey() {
        Long otherMember = 2L;
        deliveryRepository.save(new NotificationDelivery(otherMember, ZENNAM, "BIRTHDAY:1:MORNING", TODAY, "젠남", "?"));
        givenTodayMemories(myDay(100L));

        assertThat(service(MORNING_KST).sendCurrentSlot()).isEqualTo(2);

        verify(pushSender, never()).sendToMember(eq(otherMember), any());
    }

    @Test
    @DisplayName("공휴일이 아닌 날에는 전체 회원 페르소나를 조회하지 않는다")
    void ordinaryDayDoesNotReadAllMembers() {
        givenTodayMemories(myDay(100L));

        service(MORNING_KST).sendCurrentSlot();

        verify(queryRepository, never()).findPushablePersonas();
    }

    private List<Long> sentPersonas() {
        return deliveryRepository.findAll().stream()
                .filter(delivery -> delivery.getSentAt() != null)
                .map(NotificationDelivery::getPersonaId)
                .toList();
    }

    private void givenTodayMemories(AnniversaryTarget... targets) {
        when(queryRepository.findTargets(anyInt(), anyCollection(), anyCollection())).thenReturn(List.of(targets));
    }

    private void givenCategories(Object[]... rows) {
        when(queryRepository.findCategories(anyCollection())).thenReturn(List.of(rows));
    }

    private void givenActivePersonas(Long... personaIds) {
        List<Object[]> rows = new ArrayList<>();
        for (Long personaId : personaIds) {
            rows.add(new Object[]{MEMBER_ID, personaId, personaId.equals(ZENNAM) ? "젠남" : "엄마", "가족", "반말"});
        }
        when(queryRepository.findActivePersonas(anyCollection())).thenReturn(rows);
    }

    private void givenUndatedMemories(UndatedTarget... targets) {
        when(queryRepository.findUndatedTargets(anyCollection(), anyCollection(), any(), anyCollection()))
                .thenReturn(List.of(targets));
    }

    private void givenPushablePersonas(Object[]... rows) {
        when(queryRepository.findPushablePersonas()).thenReturn(List.of(rows));
    }

    private Object[] persona(Long personaId, String name, String relationship) {
        return new Object[]{MEMBER_ID, personaId, name, relationship, "반말"};
    }

    private UndatedTarget undated(Long memoryInfoId, Long personaId, Instant createdAt) {
        return new UndatedTarget(memoryInfoId * 10, memoryInfoId, MEMBER_ID, personaId, createdAt);
    }

    private AnniversaryTarget myDay(Long memoryInfoId) {
        return personaMemory(memoryInfoId, null);
    }

    private AnniversaryTarget personaMemory(Long memoryInfoId, Long personaId) {
        return new AnniversaryTarget(memoryInfoId * 10, memoryInfoId, MEMBER_ID, personaId, "제목", TODAY.minusYears(3));
    }

    private AnniversaryNotificationService service(Instant now) {
        return new AnniversaryNotificationService(
                new TodayOccasionReader(queryRepository),
                new OccasionCollector(new AnniversaryMessages(), new HolidayMessages()),
                new AnniversaryPlanner(),
                deliveryStore,
                chatRoomService,
                pushSender,
                composer,
                Clock.fixed(now, ZoneOffset.UTC),
                14,
                20,
                "https://majuhada.xyz");
    }
}
