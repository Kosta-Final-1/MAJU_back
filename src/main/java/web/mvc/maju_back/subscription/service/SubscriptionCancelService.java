package web.mvc.maju_back.subscription.service;

import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.exception.SubscriptionNotCancelableException;

//해지 신청과, 해지 예약한 구독의 만료
@Service
@RequiredArgsConstructor
public class SubscriptionCancelService {

    private final SubscriptionAccess access;

    @Transactional
    public void cancel(Long memberId) {
        access.lockMember(memberId);
        Subscription subscription = access.lockSubscription(memberId);

        switch (subscription.getStatus()) {
            case ACTIVE -> subscription.scheduleCancel();
            case PAST_DUE -> access.expire(subscription, memberId); //이용 기간이 이미 끝남
            default -> throw new SubscriptionNotCancelableException();
        }
    }

    //해지 예약한 구독을 이용 기간이 끝난 뒤 만료
    @Transactional
    public void expireCanceled(Long memberId, Instant now) {
        access.lockMember(memberId);
        Subscription subscription = access.lockSubscription(memberId);
        if (subscription.isCancelDue(now)) {
            access.expire(subscription, memberId);
        }
    }
}
