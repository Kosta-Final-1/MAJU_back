package web.mvc.maju_back.persona.analysis.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisStatus;

import java.util.List;

public interface KakaoAnalysisJobRepository extends JpaRepository<KakaoAnalysisJob, Long> {

    boolean existsByMemberIdAndStatusIn(Long memberId, List<KakaoAnalysisStatus> statuses);
}
