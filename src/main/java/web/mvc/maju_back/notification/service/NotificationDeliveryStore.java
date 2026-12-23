package web.mvc.maju_back.notification.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.notification.domain.NotificationDelivery;
import web.mvc.maju_back.notification.repository.NotificationDeliveryRepository;

/**
 * 발송 기록을 DB에 쓰는 일만 한다. 발송 기록이 곧 "발송 계획표"다.
 * 시간대마다 처음 계산한 계획을 보내기 전에 한꺼번에 저장하고, 이후 발송·재시도는 저장된 계획대로만 한다.
 * FCM 발송은 트랜잭션 밖에서 해야 해서, 저장과 보냄 표시를 짧은 트랜잭션으로 나눈다.
 * 같은 클래스 안에서 부르면 @Transactional이 적용되지 않아 서비스와 따로 둔다.
 */
@Component
@RequiredArgsConstructor
public class NotificationDeliveryStore {

    private final NotificationDeliveryRepository deliveryRepository;

    /** 오늘 이 시간대 계획을 이미 저장한 회원들이다. 이 회원들은 계획을 다시 계산해도 저장하지 않는다(처음 계획 유지). */
    @Transactional(readOnly = true)
    public Set<Long> membersWithPlan(LocalDate occasionDate, NotificationSlot slot) {
        return deliveryRepository.findAllByOccasionDateAndOccasionKeyEndingWith(occasionDate, slotSuffix(slot)).stream()
                .map(NotificationDelivery::getMemberId)
                .collect(Collectors.toSet());
    }

    /**
     * 계획한 알림을 보내기 전에 모두 저장한다(sent_at 비어 있음). 한 트랜잭션이라 전부 저장되거나 전부 안 된다.
     * 아침에 여러 페르소나가 보낼 때 하나를 보낸 뒤 중단돼도, 나머지 계획이 남아 다음 실행에서 보낸다.
     */
    @Transactional
    public void savePlans(List<PlannedNotification> plans) {
        deliveryRepository.saveAll(plans.stream()
                .map(plan -> new NotificationDelivery(
                        plan.memberId(),
                        plan.personaId(),
                        plan.occasionKey(),
                        plan.occasionDate(),
                        plan.title(),
                        plan.content()))
                .toList());
    }

    /** 오늘 이 시간대 계획 중 아직 못 보낸 것을 저장한 순서대로 꺼낸다. 처음 발송도 재시도도 이 목록으로 한다. */
    @Transactional(readOnly = true)
    public List<NotificationDelivery> findUnsent(LocalDate occasionDate, NotificationSlot slot) {
        return deliveryRepository.findAllByOccasionDateAndOccasionKeyEndingWithAndSentAtIsNullOrderByIdAsc(
                occasionDate, slotSuffix(slot));
    }

    /** FCM 발송에 성공한 뒤 부른다. 이후 실행에서는 다시 보내지 않는다. */
    @Transactional
    public void markSent(Long deliveryId, Instant sentAt) {
        deliveryRepository.findById(deliveryId).ifPresent(delivery -> delivery.markSent(sentAt));
    }

    private String slotSuffix(NotificationSlot slot) {
        return ":" + slot.name();
    }
}
