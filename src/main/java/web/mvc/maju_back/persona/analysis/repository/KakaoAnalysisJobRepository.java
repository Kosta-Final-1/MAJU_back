package web.mvc.maju_back.persona.analysis.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface KakaoAnalysisJobRepository extends JpaRepository<KakaoAnalysisJob, Long> {

    //after 이후에 만든 작업 중에서, 상태가 목록에 있는 작업이 있는지 확인
    boolean existsByMemberIdAndStatusInAndCreatedAtAfter(
            Long memberId, List<KakaoAnalysisStatus> statuses, Instant after);

    //작업 번호와 회원 번호가 모두 맞는 작업 찾기
    Optional<KakaoAnalysisJob> findByIdAndMemberId(Long id, Long memberId);
}
