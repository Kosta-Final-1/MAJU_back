package web.mvc.maju_back.subscription.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.dto.SubscriptionMeResponse;
import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

//구독 조회 전용 => 상태를 바꾸지 않음
@Service
@RequiredArgsConstructor
public class SubscriptionQueryService {

    private final SubscriptionRepository subscriptionRepository;

    //유료 혜택이 없으면(무료 회원, 혹은 PENDING/FAILED/EXPIRED) FREE로 응답
    @Transactional(readOnly = true)
    public SubscriptionMeResponse getMySubscription(Long memberId) {
        return subscriptionRepository.findByMemberId(memberId)
                .filter(Subscription::hasPaidBenefit)
                .map(SubscriptionMeResponse::from)
                .orElseGet(SubscriptionMeResponse::free);
    }
}
