package web.mvc.maju_back.notification.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * 회원별 "오늘 챙길 일" 목록으로 "이 시간대에 누가 어떤 일로 보낼지"를 정한다.
 * 일의 종류(날짜 있는 기억, 공휴일, 날짜 없는 기억)와 상관없이 같은 규칙을 쓴다. 목록은 OccasionCollector가 만든다.
 * DB나 FCM 없이 계산만 해서, 규칙을 테스트로 바로 확인할 수 있다.
 */
@Component
public class AnniversaryPlanner {

    /**
     * @param occasionsByMember 회원 id별 오늘 챙길 일. 중요한 순서이고 최대 세 개, 보낼 사람이 있는 일만 있다
     */
    public List<PlannedNotification> plan(
            LocalDate today,
            NotificationSlot slot,
            Map<Long, List<Occasion>> occasionsByMember) {
        List<PlannedNotification> planned = new ArrayList<>();
        occasionsByMember.forEach((memberId, occasions) -> {
            if (occasions.isEmpty()) {
                return;
            }
            // 같은 날 챙길 일이 여러 개면 시간대마다 하나씩 나눠 보낸다. 두 개면 아침 A, 오후 B, 저녁 A
            Occasion occasion = occasions.get(slot.ordinal() % occasions.size());
            for (AnniversaryPersona persona : senders(today, slot, occasion.candidates())) {
                planned.add(new PlannedNotification(
                        memberId,
                        occasion.memoryInfoId(),
                        persona.id(),
                        occasion.key(slot),
                        today,
                        persona.name(),
                        occasion.text().content(slot, persona.tone())));
            }
        });
        return planned;
    }

    /**
     * 이 일을 챙길 페르소나 중 이번 시간대에 보낼 사람을 고른다.
     * 아침에는 모두 보내고, 오후·저녁에는 한 명씩만 보낸다. 연도 기준으로 돌아가서 매년 보내는 사람이 바뀐다.
     */
    private List<AnniversaryPersona> senders(
            LocalDate today, NotificationSlot slot, List<AnniversaryPersona> candidates) {
        if (candidates.isEmpty() || slot == NotificationSlot.MORNING) {
            return candidates;
        }
        // 같은 기념일은 매년 월·일이 같아서, 날짜 순서(getDayOfYear)로 고르면 해마다 같은 사람이 된다. 그래서 연도로 돌린다.
        // 오후와 저녁이 같은 사람이 되지 않게 저녁은 한 칸 뒤 사람으로 고른다(두 명 이상일 때).
        int offset = slot == NotificationSlot.EVENING ? 1 : 0;
        int index = Math.floorMod(today.getYear() + offset, candidates.size());
        return List.of(candidates.get(index));
    }
}
