package web.mvc.maju_back.notification.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.notification.domain.PushDevice;

public interface PushDeviceRepository extends JpaRepository<PushDevice, Long> {

    Optional<PushDevice> findByToken(String token);

    List<PushDevice> findAllByMemberId(Long memberId);

    /**
     * 내 기기만 지우도록 회원 ID와 토큰을 함께 조건에 넣는다. 지운 개수를 돌려준다.
     * 이름만으로 만든 삭제는 "조회한 뒤 하나씩 삭제"라서, 그 사이 다른 회원이 같은 토큰을 재등록하면 그 등록까지 지울 수 있다.
     * 그래서 조건을 DELETE 한 문장에 넣어 한 번에 지운다.
     */
    @Modifying
    @Query("delete from PushDevice d where d.memberId = :memberId and d.token = :token")
    int deleteByMemberIdAndToken(@Param("memberId") Long memberId, @Param("token") String token);

    // 발송은 트랜잭션 밖에서 하므로, 만료 토큰 삭제가 따로 트랜잭션 안에서 돌게 붙인다. 위와 같은 이유로 한 문장으로 지운다.
    @Transactional
    @Modifying
    @Query("delete from PushDevice d where d.token = :token")
    int deleteByToken(@Param("token") String token);
}
