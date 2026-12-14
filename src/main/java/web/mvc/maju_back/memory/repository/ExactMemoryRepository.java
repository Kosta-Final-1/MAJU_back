package web.mvc.maju_back.memory.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import web.mvc.maju_back.memory.domain.ExactMemory;

public interface ExactMemoryRepository extends JpaRepository<ExactMemory, Long> {
}
