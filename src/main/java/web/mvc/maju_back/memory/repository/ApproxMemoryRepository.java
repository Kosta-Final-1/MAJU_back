package web.mvc.maju_back.memory.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.memory.domain.ApproxMemory;

public interface ApproxMemoryRepository extends JpaRepository<ApproxMemory, Long> {
}
