package web.mvc.maju_back.subscription.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.exception.PersonaLimitExceededException;
import web.mvc.maju_back.persona.repository.PersonaRepository;
import web.mvc.maju_back.subscription.domain.Subscription;
import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

//회원의 현재 페르소나 한도를 판단
@Service
@RequiredArgsConstructor
@Transactional
public class PersonaLimitService {

    private final SubscriptionRepository subscriptionRepository;
    private final PersonaRepository personaRepository;

    //유료 혜택이 있으면 5개, 아니면 3개(무료 플렌)
    public int getLimit(Long memberId) {
        return subscriptionRepository.findByMemberId(memberId)
                .filter(subscription -> subscription.hasPaidBenefit())
                .map(subscription -> subscription.getSubscriptionProduct().getPersonaLimit())
                .orElse(Subscription.FREE_PERSONA_LIMIT);
    }

    //페르소나를 하나 더 만들 수 있는지 확인. 호출하는 쪽에서 회원 행을 잠근 상태여야 한다
    public void checkCanAdd(Long memberId) {
        long activeCount = personaRepository.countByMemberIdAndStatusAndDeletedAtIsNull(memberId, PersonaStatus.ACTIVE);
        if (activeCount >= getLimit(memberId)) {
            throw new PersonaLimitExceededException();
        }
    }
}
