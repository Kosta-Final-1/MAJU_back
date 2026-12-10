package web.mvc.maju_back.persona.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import web.mvc.maju_back.persona.domain.Persona;

public interface PersonaRepository extends JpaRepository<Persona, Long> {

    /** 같은 회원이 같은 키로 재시도했는지 확인 */
    Optional<Persona> findByMemberIdAndIdempotencyKey(Long memberId, UUID idempotencyKey);
}
