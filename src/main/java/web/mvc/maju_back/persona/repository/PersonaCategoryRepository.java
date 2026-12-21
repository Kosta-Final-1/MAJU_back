package web.mvc.maju_back.persona.repository;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;

public interface PersonaCategoryRepository extends JpaRepository<PersonaCategory, Long> {

    List<PersonaCategory> findAllByStatus(PersonaCategoryStatus status, Sort sort);

}
