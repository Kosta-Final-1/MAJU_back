package web.mvc.maju_back.notification.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.notification.domain.NotificationDelivery;
import web.mvc.maju_back.notification.repository.NotificationDeliveryRepository;

/**
 * 발송 기록을 DB에 쓰는 일만 한다. FCM 발송은 트랜잭션 밖에서 해야 해서, 기록 확보와 보냄 표시를 짧은 트랜잭션으로 나눈다.
 * 같은 클래스 안에서 부르면 @Transactional이 적용되지 않아 서비스와 따로 둔다.
 */
@Component
@RequiredArgsConstructor
public class NotificationDeliveryStore {

    private final NotificationDeliveryRepository deliveryRepository;

    /**
     * 보내기 전에 기록을 확보하고 그 id를 돌려준다. 이미 보낸 알림이면 빈 값을 돌려줘 건너뛰게 한다.
     * 지난번에 못 보낸 기록(sent_at 없음)이 있으면 새로 만들지 않고 그 기록으로 다시 보낸다.
     * UNIQUE 제약이 없어서 중복은 이 조회로 막는다. 스케줄러가 서버 한 대에서 한 번에 하나씩 돌아서 이걸로 충분하다.
     */
    @Transactional
    public Optional<Long> claim(PlannedNotification planned) {
        Optional<NotificationDelivery> existing = deliveryRepository
                .findFirstByOccasionKeyAndPersonaIdAndOccasionDateOrderByIdAsc(
                        planned.occasionKey(), planned.personaId(), planned.occasionDate());
        if (existing.isPresent()) {
            NotificationDelivery delivery = existing.get();
            return delivery.isSent() ? Optional.empty() : Optional.of(delivery.getId());
        }
        NotificationDelivery saved = deliveryRepository.save(new NotificationDelivery(
                planned.memberId(),
                planned.personaId(),
                planned.occasionKey(),
                planned.occasionDate(),
                planned.title(),
                planned.content()));
        return Optional.of(saved.getId());
    }

    /**
     * 오늘 이 시간대에 회원마다 처음 정해 둔 알림(기념일 + 보낸 페르소나)을 모은다. 보냈든 못 보냈든 모두 넣는다.
     * 같은 시간대 안에서 기념일이 지워지거나 페르소나가 비활성화돼도, 다른 기념일이나 다른 페르소나로 바꿔 한 번 더 보내지 않게 한다.
     * 값은 plan(사유 키, 페르소나 id) 형태다.
     */
    @Transactional(readOnly = true)
    public Map<Long, Set<String>> slotPlansByMember(LocalDate occasionDate, NotificationSlot slot) {
        Map<Long, Set<String>> plansByMember = new HashMap<>();
        for (NotificationDelivery delivery : deliveryRepository
                .findAllByOccasionDateAndOccasionKeyEndingWith(occasionDate, ":" + slot.name())) {
            plansByMember.computeIfAbsent(delivery.getMemberId(), key -> new HashSet<>())
                    .add(plan(delivery.getOccasionKey(), delivery.getPersonaId()));
        }
        return plansByMember;
    }

    /** 기념일(사유 키)과 보낸 페르소나를 하나로 묶은 값이다. 예: MEMORY:12:AFTERNOON#5 */
    public static String plan(String occasionKey, Long personaId) {
        return occasionKey + "#" + personaId;
    }

    /** FCM 발송에 성공한 뒤 부른다. 이후 같은 시간대 실행에서는 건너뛴다. */
    @Transactional
    public void markSent(Long deliveryId, Instant sentAt) {
        deliveryRepository.findById(deliveryId).ifPresent(delivery -> delivery.markSent(sentAt));
    }
}
