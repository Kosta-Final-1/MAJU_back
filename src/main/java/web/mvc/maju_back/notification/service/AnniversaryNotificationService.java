package web.mvc.maju_back.notification.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import web.mvc.maju_back.chat.service.ChatRoomService;
import web.mvc.maju_back.memory.domain.constant.MemoryCategory;
import web.mvc.maju_back.notification.repository.AnniversaryQueryRepository;

/**
 * 오늘 기념일에 페르소나 이름으로 알림을 보낸다. 스케줄러가 매시 정각에 부른다.
 * 흐름: 오늘 기념일 조회 → 이번 시간대 계획 → 발송 기록 확보 → 채팅방 링크 → FCM 발송 → 보냄 표시
 */
@Slf4j
@Service
public class AnniversaryNotificationService {

    // 기념일은 한국 날짜 기준이다. 서버 Clock은 UTC라 한국 시각으로 바꿔서 본다.
    static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    // 사용자와 정한 규칙: 이 카테고리가 하나라도 붙은 기억은 보내지 않는다. 그 밖에는 카테고리가 없어도 보낸다.
    static final Set<String> EXCLUDED_CATEGORIES = Set.of(
            MemoryCategory.SECRET.getCategoryName(),
            MemoryCategory.REGRET.getCategoryName(),
            MemoryCategory.DARK_HISTORY.getCategoryName());

    private final AnniversaryQueryRepository queryRepository;
    private final AnniversaryPlanner planner;
    private final NotificationDeliveryStore deliveryStore;
    private final ChatRoomService chatRoomService;
    private final PushSender pushSender;
    private final Clock clock;
    private final int afternoonStartHour;
    private final int eveningStartHour;
    private final String frontBaseUrl;

    // 설정값은 코드에 기본값을 둬서, 공용 application.properties를 고치지 않아도 동작한다. 바꿀 때만 환경변수로 넣는다.
    public AnniversaryNotificationService(
            AnniversaryQueryRepository queryRepository,
            AnniversaryPlanner planner,
            NotificationDeliveryStore deliveryStore,
            ChatRoomService chatRoomService,
            PushSender pushSender,
            Clock clock,
            @Value("${app.notification.anniversary.afternoon-start-hour:14}") int afternoonStartHour,
            @Value("${app.notification.anniversary.evening-start-hour:20}") int eveningStartHour,
            @Value("${app.notification.front-base-url:https://majuhada.xyz}") String frontBaseUrl) {
        this.queryRepository = queryRepository;
        this.planner = planner;
        this.deliveryStore = deliveryStore;
        this.chatRoomService = chatRoomService;
        this.pushSender = pushSender;
        this.clock = clock;
        this.afternoonStartHour = afternoonStartHour;
        this.eveningStartHour = eveningStartHour;
        this.frontBaseUrl = frontBaseUrl;
    }

    /** 지금 시간대의 기념일 알림을 보내고, 실제로 보낸 건수를 돌려준다. 이미 보낸 알림은 건너뛴다. */
    public int sendCurrentSlot() {
        ZonedDateTime now = clock.instant().atZone(KOREA);
        LocalDate today = now.toLocalDate();
        NotificationSlot slot = NotificationSlot.at(now.getHour(), afternoonStartHour, eveningStartHour);

        List<PlannedNotification> planned = plan(today, slot);
        if (planned.isEmpty()) {
            return 0;
        }
        Map<Long, Set<String>> firstPlans = deliveryStore.slotPlansByMember(today, slot);
        int sentCount = 0;
        for (PlannedNotification notification : planned) {
            if (isOutsideFirstPlan(notification, firstPlans)) {
                continue;
            }
            if (send(notification)) {
                sentCount++;
            }
        }
        log.info("기념일 알림 발송 date={} slot={} planned={} sent={}", today, slot, planned.size(), sentCount);
        return sentCount;
    }

    private List<PlannedNotification> plan(LocalDate today, NotificationSlot slot) {
        List<AnniversaryTarget> targets = queryRepository.findTargets(
                today.getMonthValue(), AnniversaryDays.of(today), EXCLUDED_CATEGORIES);
        if (targets.isEmpty()) {
            return List.of();
        }
        Set<Long> memoryInfoIds = new HashSet<>();
        for (AnniversaryTarget target : targets) {
            memoryInfoIds.add(target.memoryInfoId());
        }
        Map<Long, Set<String>> categories = categoriesByMemory(memoryInfoIds);
        // 대상 조회와 카테고리 조회 사이에 기억이 "비밀" 등으로 바뀌었을 수 있어, 새로 읽은 카테고리로 한 번 더 거른다.
        List<AnniversaryTarget> allowed = targets.stream()
                .filter(target -> !hasExcludedCategory(categories.get(target.memoryInfoId())))
                .toList();
        if (allowed.isEmpty()) {
            return List.of();
        }
        Set<Long> memberIds = new LinkedHashSet<>();
        for (AnniversaryTarget target : allowed) {
            memberIds.add(target.memberId());
        }
        return planner.plan(today, slot, allowed, categories, personasByMember(memberIds));
    }

    private boolean hasExcludedCategory(Set<String> categories) {
        return categories != null && categories.stream().anyMatch(EXCLUDED_CATEGORIES::contains);
    }

    /**
     * 이 회원에게 오늘 이 시간대에 처음 정해 둔 알림(기념일 + 페르소나)이 있고, 이번 알림이 그중 하나가 아니면 true다.
     * 처음 정한 것 중 못 보낸 건만 다시 보내고, 다른 기념일이나 다른 페르소나로 바꿔 보내지 않는다.
     * 예: 9시에 A를 보낸 뒤 A를 지우면 10시에는 B가 뽑혀도 보내지 않는다. 오후에 젠남이 보낸 뒤 젠남을 비활성화해도 엄마가 대신 보내지 않는다.
     * 아침에 여러 페르소나가 보내는 알림은 첫 실행 때 모두 기록돼서 그대로 다시 보낼 수 있다.
     */
    private boolean isOutsideFirstPlan(PlannedNotification notification, Map<Long, Set<String>> firstPlans) {
        Set<String> plans = firstPlans.get(notification.memberId());
        return plans != null
                && !plans.contains(NotificationDeliveryStore.plan(notification.occasionKey(), notification.personaId()));
    }

    private Map<Long, Set<String>> categoriesByMemory(Set<Long> memoryInfoIds) {
        Map<Long, Set<String>> categories = new LinkedHashMap<>();
        for (Object[] row : queryRepository.findCategories(memoryInfoIds)) {
            categories.computeIfAbsent((Long) row[0], key -> new HashSet<>()).add((String) row[1]);
        }
        return categories;
    }

    // 조회 결과가 회원·id 순서라, 순서를 지키며 회원별로 묶는다. 오후·저녁에 돌아가며 고를 때 이 순서를 쓴다.
    private Map<Long, List<AnniversaryPersona>> personasByMember(Set<Long> memberIds) {
        Map<Long, List<AnniversaryPersona>> personas = new LinkedHashMap<>();
        for (Object[] row : queryRepository.findActivePersonas(memberIds)) {
            personas.computeIfAbsent((Long) row[0], key -> new ArrayList<>())
                    .add(new AnniversaryPersona((Long) row[1], (String) row[2]));
        }
        return personas;
    }

    /**
     * 알림 한 건을 보낸다. 실패해도 예외를 던지지 않고 false를 돌려줘, 한 건 때문에 나머지가 멈추지 않게 한다.
     * 보낸 기록이 남지 않은 건(sent_at 없음)은 같은 시간대의 다음 정각 실행에서 다시 보낸다.
     */
    private boolean send(PlannedNotification notification) {
        try {
            Optional<Long> deliveryId = deliveryStore.claim(notification);
            if (deliveryId.isEmpty()) {
                return false;
            }
            String link = chatRoomLink(notification);
            // FCM 호출은 오래 걸릴 수 있어 DB 트랜잭션 밖에서 한다.
            int sentDevices = pushSender.sendToMember(
                    notification.memberId(), new PushMessage(notification.title(), notification.content(), link));
            if (sentDevices == 0) {
                // 받을 기기가 없거나 모두 실패했다. 보냄 표시를 하지 않아 다음 실행 때 다시 시도한다.
                return false;
            }
            markSent(notification, deliveryId.get());
            return true;
        } catch (RuntimeException exception) {
            // 알림 내용이나 토큰은 남기지 않고 어느 건인지만 남긴다.
            log.warn("기념일 알림 발송 실패 memberId={} personaId={} key={} error={}",
                    notification.memberId(), notification.personaId(), notification.occasionKey(),
                    exception.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * 푸시는 이미 나갔으니, 보냄 표시 저장이 실패해도 "발송 실패"로 보지 않는다.
     * 표시가 남지 않으면 다음 정각에 같은 알림이 한 번 더 갈 수 있어, 따로 ERROR로 남겨 바로 알 수 있게 한다.
     * 한 번 덜 가는 것보다 드물게 한 번 더 가는 쪽을 택했다(보내기 전에 표시하면 실제로 못 보낸 알림이 빠진다).
     */
    private void markSent(PlannedNotification notification, Long deliveryId) {
        try {
            deliveryStore.markSent(deliveryId, clock.instant());
        } catch (RuntimeException exception) {
            log.error("기념일 알림은 보냈지만 보냄 표시를 저장하지 못함. 다음 정각에 한 번 더 갈 수 있음 deliveryId={} memberId={} key={} error={}",
                    deliveryId, notification.memberId(), notification.occasionKey(),
                    exception.getClass().getSimpleName());
        }
    }

    // 누르면 그 페르소나와의 채팅방이 열리게 한다. 방이 없으면 팀원의 ChatRoomService가 새로 만든다(페르소나마다 방 하나).
    private String chatRoomLink(PlannedNotification notification) {
        String chatRoomId = chatRoomService.create(notification.memberId(), notification.personaId()).chatRoomId();
        return frontBaseUrl + "/chat-rooms/" + chatRoomId;
    }
}
