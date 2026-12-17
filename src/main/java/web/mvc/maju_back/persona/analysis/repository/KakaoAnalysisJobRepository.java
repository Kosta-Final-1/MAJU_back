package web.mvc.maju_back.persona.analysis.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisStatus;

import java.util.List;
import java.util.Optional;

public interface KakaoAnalysisJobRepository extends JpaRepository<KakaoAnalysisJob, Long> {

    boolean existsByMemberIdAndStatusIn(Long memberId, List<KakaoAnalysisStatus> statuses);

    //작업 번호와 회원 번호가 모두 맞는 작업 찾기
    Optional<KakaoAnalysisJob> findByIdAndMemberId(Long id, Long memberId);
}
