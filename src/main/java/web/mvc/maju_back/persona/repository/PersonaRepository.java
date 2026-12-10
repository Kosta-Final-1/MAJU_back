package web.mvc.maju_back.persona.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import web.mvc.maju_back.persona.domain.Persona;

public interface PersonaRepository extends JpaRepository<Persona, Long> {
}
