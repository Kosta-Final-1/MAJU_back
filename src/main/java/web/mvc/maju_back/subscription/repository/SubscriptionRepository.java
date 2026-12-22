package web.mvc.maju_back.subscription.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import web.mvc.maju_back.subscription.domain.Subscription;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {

    Optional<Subscription> findByMemberId(Long memberId);

    //같은 회원이 구독하기를 거의 동시에 여러번 누르거나 네트워크 재시도 등으로 같은 요청이 겹쳐 들어와도
    //한번에 하나씩만 처리되도록 하는 코드

    //이 행을 읽으면 동시에 쓰기 작업을 막음(비관적 락 -> 누가 동시에 건드릴거라고 가정하고 막아버리는 방식)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Subscription> findForUpdateByMemberId(Long memberId); //find(조회) ForUpdate(잠궈서)
}
