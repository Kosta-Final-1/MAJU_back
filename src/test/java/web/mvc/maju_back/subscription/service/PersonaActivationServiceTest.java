package web.mvc.maju_back.subscription.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:maju-persona-activation",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.security.jwt.secret-base64=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE="
})
@Transactional
@web.mvc.maju_back.auth.MockSignupVerification
class PersonaActivationServiceTest {

    @Autowired
    private PersonaActivationService service;

    @Autowired
    private EntityManager entityManager;

    //비활성화·복구는 사용자가 고친 것이 아니므로 목록 순서를 바꾸면 안 된다
    @Test
    void keepsUpdatedAtWhenDeactivatingAndRestoring() {
        var member = new Member("member@example.com", "hash", "마주");
        entityManager.persist(member);
        var older = activePersona(member, "하루");
        var newer = activePersona(member, "이틀");
        entityManager.flush();
        Instant olderUpdatedAt = reload(older).getUpdatedAt();

        service.deactivateOverLimit(member.getId(), 1);

        var deactivated = reload(older);
        assertEquals(PersonaStatus.INACTIVE, deactivated.getStatus());
        assertEquals(olderUpdatedAt, deactivated.getUpdatedAt());
        assertEquals(PersonaStatus.ACTIVE, reload(newer).getStatus());

        service.restore(member.getId(), 2);

        var restored = reload(older);
        assertEquals(PersonaStatus.ACTIVE, restored.getStatus());
        assertEquals(olderUpdatedAt, restored.getUpdatedAt());
    }

    private Persona activePersona(Member member, String name) {
        var persona = Persona.create(member, new PersonaInfo(name, "자기", "연인", "다정한", "반말", null));
        persona.activate();
        entityManager.persist(persona);
        return persona;
    }

    private Persona reload(Persona persona) {
        entityManager.flush();
        entityManager.clear();
        return entityManager.find(Persona.class, persona.getId());
    }
}
