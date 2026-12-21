package web.mvc.maju_back.memory.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.memory.domain.ExactMemory;

import java.util.List;

public interface ExactMemoryRepository extends JpaRepository<ExactMemory, Long> {
    List<ExactMemory> findByMemoryInfoId(Long memoryInfoId);
}
