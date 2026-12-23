package web.mvc.maju_back.notification.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.notification.domain.NotificationDelivery;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {
    // 보내기 전에 "이 사유·페르소나·날짜로 기록이 있나"를 본다. UNIQUE가 없어 여러 건일 수 있어 가장 먼저 만든 것을 쓴다.
    Optional<NotificationDelivery> findFirstByOccasionKeyAndPersonaIdAndOccasionDateOrderByIdAsc(
            String occasionKey, Long personaId, LocalDate occasionDate);

    // 오늘 날짜 알림 중 아직 못 보낸 것을 다시 보낼 때 쓴다.
    List<NotificationDelivery> findAllByOccasionDateAndSentAtIsNull(LocalDate occasionDate);

    // 오늘 이 시간대에 이미 정해 둔 알림을 본다. 사유 키가 ":MORNING"처럼 시간대로 끝나서 끝부분으로 고른다.
    List<NotificationDelivery> findAllByOccasionDateAndOccasionKeyEndingWith(LocalDate occasionDate, String slotSuffix);
}
