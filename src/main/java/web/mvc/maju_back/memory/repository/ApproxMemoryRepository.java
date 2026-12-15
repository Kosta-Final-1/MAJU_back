package web.mvc.maju_back.memory.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.memory.domain.ApproxMemory;

import java.util.List;

public interface ApproxMemoryRepository extends JpaRepository<ApproxMemory, Long> {
    List<ApproxMemory> findByMemoryInfoId(Long memoryInfoId);
}
