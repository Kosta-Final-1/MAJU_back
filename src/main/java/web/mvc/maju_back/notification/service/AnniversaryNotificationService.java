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
import web.mvc.maju_back.notification.domain.NotificationDelivery;
import web.mvc.maju_back.notification.repository.AnniversaryQueryRepository;

/**
 * 오늘 기념일에 페르소나 이름으로 알림을 보낸다. 스케줄러가 매시 정각에 부른다.
 * 발송 기록이 곧 "발송 계획표"다. 흐름은 두 단계다.
 * 1. 계획: 오늘 기념일을 조회해 이번 시간대 계획을 계산하고, 아직 계획이 없는 회원 것만 보내기 전에 한꺼번에 저장한다.
 * 2. 발송: 저장된 계획 중 못 보낸 것을, 아직 유효하면 보낸다. 재시도도 다시 계산한 계획이 아니라 저장된 계획대로 한다.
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
    private final OccasionCollector occasionCollector;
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
            OccasionCollector occasionCollector,
            AnniversaryPlanner planner,
            NotificationDeliveryStore deliveryStore,
            ChatRoomService chatRoomService,
            PushSender pushSender,
            Clock clock,
            @Value("${app.notification.anniversary.afternoon-start-hour:14}") int afternoonStartHour,
            @Value("${app.notification.anniversary.evening-start-hour:20}") int eveningStartHour,
            @Value("${app.notification.front-base-url:https://majuhada.xyz}") String frontBaseUrl) {
        this.queryRepository = queryRepository;
        this.occasionCollector = occasionCollector;
        this.planner = planner;
        this.deliveryStore = deliveryStore;
        this.chatRoomService = chatRoomService;
        this.pushSender = pushSender;
        this.clock = clock;
        this.afternoonStartHour = afternoonStartHour;
        this.eveningStartHour = eveningStartHour;
        this.frontBaseUrl = frontBaseUrl;
    }

    /** 지금 시간대의 기념일 알림을 보내고, 실제로 보낸 건수를 돌려준다. 이미 보낸 알림은 다시 보내지 않는다. */
    public int sendCurrentSlot() {
        ZonedDateTime now = clock.instant().atZone(KOREA);
        LocalDate today = now.toLocalDate();
        NotificationSlot slot = NotificationSlot.at(now.getHour(), afternoonStartHour, eveningStartHour);

        TodayAnniversaries current = loadToday(today);
        int newPlans = saveNewPlans(today, slot, current);

        int sentCount = 0;
        List<NotificationDelivery> unsent = deliveryStore.findUnsent(today, slot);
        for (NotificationDelivery delivery : unsent) {
            // 계획을 저장한 뒤 기억이 지워졌거나 페르소나가 비활성화됐으면 보내지 않고, 다른 것으로 대체하지도 않는다.
            if (current.isStillValid(delivery) && send(delivery)) {
                sentCount++;
            }
        }
        log.info("기념일 알림 발송 date={} slot={} newPlans={} unsent={} sent={}",
                today, slot, newPlans, unsent.size(), sentCount);
        return sentCount;
    }

    /**
     * 이번 시간대 계획을 계산해, 아직 계획을 저장하지 않은 회원 것만 보내기 전에 저장한다. 저장한 건수를 돌려준다.
     * 이미 저장한 회원은 다시 계산한 결과가 달라도(기억 삭제·페르소나 변경 등) 처음 계획을 그대로 둔다.
     */
    private int saveNewPlans(LocalDate today, NotificationSlot slot, TodayAnniversaries current) {
        if (current.targets().isEmpty()) {
            return 0;
        }
        Set<Long> planned = deliveryStore.membersWithPlan(today, slot);
        // 공휴일과 날짜 없는 기억은 다음 단계에서 넘긴다. 지금은 날짜 있는 기억만 넘겨 운영 동작을 그대로 둔다.
        Map<Long, List<Occasion>> occasions = occasionCollector.collect(
                current.targets(), current.categories(), List.of(), Optional.empty(), current.personasByMember());
        List<PlannedNotification> newPlans = planner
                .plan(today, slot, occasions)
                .stream()
                .filter(plan -> !planned.contains(plan.memberId()))
                .toList();
        if (!newPlans.isEmpty()) {
            deliveryStore.savePlans(newPlans);
        }
        return newPlans.size();
    }

    // 오늘 보낼 수 있는 기념일과 그 회원들의 ACTIVE 페르소나를 지금 시점 기준으로 읽는다. 새 계획과 유효성 확인에 같이 쓴다.
    private TodayAnniversaries loadToday(LocalDate today) {
        List<AnniversaryTarget> targets = queryRepository.findTargets(
                today.getMonthValue(), AnniversaryDays.of(today), EXCLUDED_CATEGORIES);
        if (targets.isEmpty()) {
            return new TodayAnniversaries(List.of(), Map.of(), Map.of());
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
            return new TodayAnniversaries(List.of(), Map.of(), Map.of());
        }
        Set<Long> memberIds = new LinkedHashSet<>();
        for (AnniversaryTarget target : allowed) {
            memberIds.add(target.memberId());
        }
        return new TodayAnniversaries(allowed, categories, personasByMember(memberIds));
    }

    private boolean hasExcludedCategory(Set<String> categories) {
        return categories != null && categories.stream().anyMatch(EXCLUDED_CATEGORIES::contains);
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
                    .add(new AnniversaryPersona((Long) row[1], (String) row[2], (String) row[3], (String) row[4]));
        }
        return personas;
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

    /**
     * 지금 시점에 읽은 오늘 기념일과 회원별 ACTIVE 페르소나다.
     * 저장된 계획을 보내기 직전에, 그 기억이 지금도 그 페르소나가 보낼 기념일인지 확인하는 데 쓴다.
     */
    private record TodayAnniversaries(
            List<AnniversaryTarget> targets,
            Map<Long, Set<String>> categories,
            Map<Long, List<AnniversaryPersona>> personasByMember) {

        /**
         * 기억이 아직 오늘 대상이고, 지금도 그 페르소나와 연결돼 있으면 true다.
         * 기억과 페르소나를 따로 보면, 기억의 연결이 젠남에서 엄마로 바뀌어도 둘 다 남아 있어 젠남이 다시 보내게 된다.
         * - "나의 날"(페르소나 없는 줄이 있음)이면 회원의 ACTIVE 페르소나 누구나 보낼 수 있다.
         * - 특정 페르소나와 연결된 기억이면 지금 연결된 페르소나만 보낼 수 있다. 대상 조회가 ACTIVE 페르소나 줄만 남겨서 비활성도 걸러진다.
         */
        private boolean isStillValid(NotificationDelivery delivery) {
            Long memoryInfoId = delivery.memoryInfoId();
            List<AnniversaryTarget> rows = targets.stream()
                    .filter(target -> target.memberId().equals(delivery.getMemberId())
                            && target.memoryInfoId().equals(memoryInfoId))
                    .toList();
            if (rows.isEmpty()) {
                return false;
            }
            boolean forAllPersonas = rows.stream().anyMatch(row -> row.personaId() == null);
            if (forAllPersonas) {
                return personasByMember.getOrDefault(delivery.getMemberId(), List.of()).stream()
                        .anyMatch(persona -> persona.id().equals(delivery.getPersonaId()));
            }
            return rows.stream().anyMatch(row -> delivery.getPersonaId().equals(row.personaId()));
        }
    }
}
