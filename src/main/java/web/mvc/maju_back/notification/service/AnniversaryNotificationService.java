package web.mvc.maju_back.notification.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import web.mvc.maju_back.chat.service.ChatRoomService;
import web.mvc.maju_back.notification.domain.NotificationDelivery;

/**
 * 오늘 챙길 날(날짜 있는 기억의 기념일, 공휴일, 날짜 없는 기억을 남긴 날)에 페르소나 이름으로 알림을 보낸다.
 * 스케줄러가 매시 정각에 부른다. 발송 기록이 곧 "발송 계획표"다. 흐름은 두 단계다.
 * 1. 계획: 오늘 챙길 것을 읽어 이번 시간대 계획을 계산하고, 아직 계획이 없는 회원 것만 보내기 전에 한꺼번에 저장한다.
 * 2. 발송: 저장된 계획 중 못 보낸 것을, 아직 유효하면 보낸다. 재시도도 다시 계산한 계획이 아니라 저장된 계획대로 한다.
 */
@Slf4j
@Service
public class AnniversaryNotificationService {

    // 기념일은 한국 날짜 기준이다. 서버 Clock은 UTC라 한국 시각으로 바꿔서 본다.
    static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final TodayOccasionReader reader;
    private final OccasionCollector occasionCollector;
    private final AnniversaryPlanner planner;
    private final NotificationDeliveryStore deliveryStore;
    private final ChatRoomService chatRoomService;
    private final PushSender pushSender;
    private final PushTextComposer composer;
    private final Clock clock;
    private final int afternoonStartHour;
    private final int eveningStartHour;
    private final String frontBaseUrl;

    // 설정값은 코드에 기본값을 둬서, 공용 application.properties를 고치지 않아도 동작한다. 바꿀 때만 환경변수로 넣는다.
    public AnniversaryNotificationService(
            TodayOccasionReader reader,
            OccasionCollector occasionCollector,
            AnniversaryPlanner planner,
            NotificationDeliveryStore deliveryStore,
            ChatRoomService chatRoomService,
            PushSender pushSender,
            PushTextComposer composer,
            Clock clock,
            @Value("${app.notification.anniversary.afternoon-start-hour:14}") int afternoonStartHour,
            @Value("${app.notification.anniversary.evening-start-hour:20}") int eveningStartHour,
            @Value("${app.notification.front-base-url:https://majuhada.xyz}") String frontBaseUrl) {
        this.reader = reader;
        this.occasionCollector = occasionCollector;
        this.planner = planner;
        this.deliveryStore = deliveryStore;
        this.chatRoomService = chatRoomService;
        this.pushSender = pushSender;
        this.composer = composer;
        this.clock = clock;
        this.afternoonStartHour = afternoonStartHour;
        this.eveningStartHour = eveningStartHour;
        this.frontBaseUrl = frontBaseUrl;
    }

    /** 지금 시간대의 알림을 보내고, 실제로 보낸 건수를 돌려준다. 이미 보낸 알림은 다시 보내지 않는다. */
    public int sendCurrentSlot() {
        ZonedDateTime now = clock.instant().atZone(KOREA);
        LocalDate today = now.toLocalDate();
        NotificationSlot slot = NotificationSlot.at(now.getHour(), afternoonStartHour, eveningStartHour);

        TodayOccasions current = reader.read(today);
        int newPlans = saveNewPlans(today, slot, current);

        int sentCount = 0;
        List<NotificationDelivery> unsent = deliveryStore.findUnsent(today, slot);
        for (NotificationDelivery delivery : unsent) {
            // 계획을 저장한 뒤 기억이 지워졌거나 페르소나가 비활성화·관계 변경됐으면 보내지 않고, 다른 것으로 대체하지도 않는다.
            if (current.isStillValid(delivery) && send(delivery)) {
                sentCount++;
            }
        }
        log.info("기념일 알림 발송 date={} slot={} holiday={} newPlans={} unsent={} sent={}",
                today, slot, current.holiday().map(Holiday::name).orElse("-"), newPlans, unsent.size(), sentCount);
        return sentCount;
    }

    /**
     * 이번 시간대 계획을 계산해, 아직 계획을 저장하지 않은 회원 것만 보내기 전에 저장한다. 저장한 건수를 돌려준다.
     * 이미 저장한 회원은 다시 계산한 결과가 달라도(기억 삭제·페르소나 변경 등) 처음 계획을 그대로 둔다.
     */
    private int saveNewPlans(LocalDate today, NotificationSlot slot, TodayOccasions current) {
        if (current.isEmpty()) {
            return 0;
        }
        Set<Long> planned = deliveryStore.membersWithPlan(today, slot);
        Map<Long, List<Occasion>> occasions = occasionCollector.collect(
                current.datedTargets(), current.categories(), current.undatedTargets(), current.holiday(),
                current.personasByMember(), current.holidayPersonasByMember());
        List<PlannedNotification> newPlans = planner
                .plan(today, slot, occasions)
                .stream()
                .filter(plan -> !planned.contains(plan.memberId()))
                .toList();
        if (!newPlans.isEmpty()) {
            // AI 문구는 저장 전에 한 번만 만든다. 여기는 DB 트랜잭션 밖이라 AI 호출이 트랜잭션을 붙잡지 않는다.
            deliveryStore.savePlans(composer.compose(newPlans, slot, current.holiday()));
        }
        return newPlans.size();
    }

    /**
     * 저장된 알림 한 건을 보낸다. 실패해도 예외를 던지지 않고 false를 돌려줘, 한 건 때문에 나머지가 멈추지 않게 한다.
     * 못 보낸 건은 sent_at이 비어 있어 같은 시간대의 다음 정각 실행에서 다시 보낸다.
     */
    private boolean send(NotificationDelivery delivery) {
        try {
            String link = chatRoomLink(delivery);
            // FCM 호출은 오래 걸릴 수 있어 DB 트랜잭션 밖에서 한다. 문구는 계획할 때 저장한 그대로 보낸다.
            int sentDevices = pushSender.sendToMember(
                    delivery.getMemberId(), new PushMessage(delivery.getTitle(), delivery.getContent(), link));
            if (sentDevices == 0) {
                // 받을 기기가 없거나 모두 실패했다. 보냄 표시를 하지 않아 다음 실행 때 다시 시도한다.
                return false;
            }
            markSent(delivery);
            return true;
        } catch (RuntimeException exception) {
            // 알림 내용이나 토큰은 남기지 않고 어느 건인지만 남긴다.
            log.warn("기념일 알림 발송 실패 deliveryId={} memberId={} personaId={} key={} error={}",
                    delivery.getId(), delivery.getMemberId(), delivery.getPersonaId(), delivery.getOccasionKey(),
                    exception.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * 푸시는 이미 나갔으니, 보냄 표시 저장이 실패해도 "발송 실패"로 보지 않는다.
     * 표시가 남지 않으면 다음 정각에 같은 알림이 한 번 더 갈 수 있어, 따로 ERROR로 남겨 바로 알 수 있게 한다.
     * 한 번 덜 가는 것보다 드물게 한 번 더 가는 쪽을 택했다(보내기 전에 표시하면 실제로 못 보낸 알림이 빠진다).
     */
    private void markSent(NotificationDelivery delivery) {
        try {
            deliveryStore.markSent(delivery.getId(), clock.instant());
        } catch (RuntimeException exception) {
            log.error("기념일 알림은 보냈지만 보냄 표시를 저장하지 못함. 다음 정각에 한 번 더 갈 수 있음 deliveryId={} memberId={} key={} error={}",
                    delivery.getId(), delivery.getMemberId(), delivery.getOccasionKey(),
                    exception.getClass().getSimpleName());
        }
    }

    // 누르면 그 페르소나와의 채팅방이 열리게 한다. 방이 없으면 팀원의 ChatRoomService가 새로 만든다(페르소나마다 방 하나).
    private String chatRoomLink(NotificationDelivery delivery) {
        String chatRoomId = chatRoomService.create(delivery.getMemberId(), delivery.getPersonaId()).chatRoomId();
        return frontBaseUrl + "/chat-rooms/" + chatRoomId;
    }
}
