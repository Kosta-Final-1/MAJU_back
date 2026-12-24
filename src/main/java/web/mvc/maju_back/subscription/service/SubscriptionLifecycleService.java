package web.mvc.maju_back.subscription.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.exception.SubscriptionNotCancelableException;
import web.mvc.maju_back.subscription.exception.SubscriptionNotFoundException;
import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

//해지·환불·갱신·만료의 상태 저장. 토스 호출은 여기서 하지 않는다
@Service
@RequiredArgsConstructor
public class SubscriptionLifecycleService {

    private final SubscriptionRepository subscriptionRepository;
    private final MemberRepository memberRepository;
    private final PersonaActivationService personaActivationService;

    @Transactional
    public void cancel(Long memberId) {
        lockMember(memberId);
        Subscription subscription = lockSubscription(memberId);

        switch (subscription.getStatus()) {
            case ACTIVE -> subscription.scheduleCancel();
            case PAST_DUE -> expire(subscription, memberId); //이용 기간이 이미 끝남
            default -> throw new SubscriptionNotCancelableException();
        }
    }

    //페르소나 생성·수정과 같은 순서(회원 → 구독)로 잠금. 탈퇴한 회원이면 false
    private boolean lockMember(Long memberId) {
        return memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .isPresent();
    }

    private Subscription lockSubscription(Long memberId) {
        return subscriptionRepository.findForUpdateByMemberId(memberId)
                .orElseThrow(SubscriptionNotFoundException::new);
    }

    private void expire(Subscription subscription, Long memberId) {
        subscription.expire();
        personaActivationService.deactivateOverLimit(memberId, Subscription.FREE_PERSONA_LIMIT);
    }
}
