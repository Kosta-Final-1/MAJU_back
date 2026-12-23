package web.mvc.maju_back.subscription.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.exception.PersonaLimitExceededException;
import web.mvc.maju_back.persona.repository.PersonaRepository;
import web.mvc.maju_back.subscription.repository.SubscriptionRepository;

class PersonaLimitServiceTest {

    private final SubscriptionRepository subscriptionRepository = mock(SubscriptionRepository.class);
    private final PersonaRepository personaRepository = mock(PersonaRepository.class);
    private final PersonaLimitService personaLimitService =
            new PersonaLimitService(subscriptionRepository, personaRepository);

    @Test
    void freeMemberCanHaveUpToThreeActivePersonas() {
        when(subscriptionRepository.findByMemberId(1L)).thenReturn(Optional.empty());

        givenActiveCount(2);
        assertDoesNotThrow(() -> personaLimitService.checkCanAdd(1L));

        givenActiveCount(3);
        assertThrows(PersonaLimitExceededException.class, () -> personaLimitService.checkCanAdd(1L));
    }

    private void givenActiveCount(long count) {
        when(personaRepository.countByMemberIdAndStatusAndDeletedAtIsNull(1L, PersonaStatus.ACTIVE))
                .thenReturn(count);
    }
}
