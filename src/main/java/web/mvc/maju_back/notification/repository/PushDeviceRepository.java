package web.mvc.maju_back.notification.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.notification.domain.PushDevice;

public interface PushDeviceRepository extends JpaRepository<PushDevice, Long> {

    Optional<PushDevice> findByToken(String token);

    List<PushDevice> findAllByMemberId(Long memberId);

    /** 내 기기만 지우도록 회원 ID를 함께 조건에 넣는다. 지운 개수를 돌려준다. */
    long deleteByMemberIdAndToken(Long memberId, String token);

    // 발송은 트랜잭션 밖에서 하므로, 만료 토큰 삭제가 따로 트랜잭션 안에서 돌게 붙인다.
    @Transactional
    void deleteByToken(String token);
}
