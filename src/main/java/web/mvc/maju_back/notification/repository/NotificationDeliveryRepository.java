package web.mvc.maju_back.notification.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import web.mvc.maju_back.notification.domain.NotificationDelivery;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {

    // 오늘 이 시간대에 저장해 둔 발송 계획을 본다. 사유 키가 ":MORNING"처럼 시간대로 끝나서 끝부분으로 고른다.
    List<NotificationDelivery> findAllByOccasionDateAndOccasionKeyEndingWith(LocalDate occasionDate, String slotSuffix);

    // 오늘 이 시간대 계획 중 아직 못 보낸 것을 저장한 순서대로 꺼낸다. 발송과 재시도는 모두 이 목록으로 한다.
    List<NotificationDelivery> findAllByOccasionDateAndOccasionKeyEndingWithAndSentAtIsNullOrderByIdAsc(
            LocalDate occasionDate, String slotSuffix);
}
