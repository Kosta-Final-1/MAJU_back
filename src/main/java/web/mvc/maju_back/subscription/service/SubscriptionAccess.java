package web.mvc.maju_back.subscription.service;

import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.exception.SubscriptionNotFoundException;
import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

//해지·환불·갱신에서 함께 쓰는 잠금과 만료 처리. 호출하는 쪽의 트랜잭션 안에서 부른다
@Component
@RequiredArgsConstructor
public class SubscriptionAccess {

    private final SubscriptionRepository subscriptionRepository;
    private final MemberRepository memberRepository;
    private final PersonaActivationService personaActivationService;

    //페르소나 생성·수정과 같은 순서(회원 → 구독)로 잠금. 탈퇴한 회원이면 false
    public boolean lockMember(Long memberId) {
        return memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .isPresent();
    }

    public Subscription lockSubscription(Long memberId) {
        return subscriptionRepository.findForUpdateByMemberId(memberId)
                .orElseThrow(SubscriptionNotFoundException::new);
    }

    public void expire(Subscription subscription, Long memberId) {
        subscription.expire();
        personaActivationService.deactivateOverLimit(memberId, Subscription.FREE_PERSONA_LIMIT);
    }
}
