package web.mvc.maju_back.persona.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;

public interface PersonaCategoryRepository extends JpaRepository<PersonaCategory, Long> {

    List<PersonaCategory> findAllByStatus(PersonaCategoryStatus status, Sort sort);

    /**
     * 서비스에서 고른 카테고리가 RELATIONSHIP인지 검증
     */
    Optional<PersonaCategory> findByIdAndStatus(Long id, PersonaCategoryStatus status);
}
