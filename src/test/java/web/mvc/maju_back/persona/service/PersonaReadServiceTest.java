package web.mvc.maju_back.persona.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.dto.PersonaDetailResponse;
import web.mvc.maju_back.persona.dto.PersonaSummaryResponse;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;
import web.mvc.maju_back.persona.repository.PersonaRepository;

class PersonaReadServiceTest {

    private final PersonaRepository personaRepository = mock(PersonaRepository.class);

    private final PersonaService personaService = new PersonaServiceImpl(
            mock(MemberRepository.class), personaRepository, mock(PersonaCategoryRepository.class));

    @Test
    void returnsSummariesInRepositoryOrder() {
        when(personaRepository.findByMemberIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(1L))
                .thenReturn(List.of(persona("하루"), persona("레이")));

        List<PersonaSummaryResponse> result = personaService.getPersonas(1L);

        // 정렬은 DB가 하므로 Service는 받은 순서를 바꾸지 않아야 한다
        assertEquals(List.of("하루", "레이"), result.stream().map(PersonaSummaryResponse::name).toList());
        assertEquals("연인", result.get(0).relationshipDescription());
        assertEquals(PersonaStatus.DRAFT, result.get(0).status());
    }

    @Test
    void returnsEmptyListWhenMemberHasNoPersona() {
        when(personaRepository.findByMemberIdAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(1L))
                .thenReturn(List.of());

        assertEquals(List.of(), personaService.getPersonas(1L));
    }

    @Test
    void returnsAllSettingsOfOwnPersona() {
        when(personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(10L, 1L))
                .thenReturn(Optional.of(persona("하루")));

        PersonaDetailResponse result = personaService.getPersona(1L, 10L);

        assertEquals("하루", result.name());
        assertEquals("자기", result.userCallName());
        assertEquals("반말,다정하게", result.speechStyle());
        assertEquals("기념일을 챙긴다", result.backgroundRules());
        assertEquals(PersonaStatus.DRAFT, result.status());
    }

    @Test
    void throwsWhenPersonaIsMissingOrNotOwned() {
        // 없는 페르소나와 남의 페르소나 모두 회원 ID 조건 때문에 조회 결과가 비어 있다
        when(personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(10L, 1L))
                .thenReturn(Optional.empty());

        assertThrows(PersonaNotFoundException.class, () -> personaService.getPersona(1L, 10L));
    }

    private Persona persona(String name) {
        return Persona.create(mock(Member.class),
                new PersonaInfo(name, "자기", "연인", "다정한", "반말,다정하게", "기념일을 챙긴다"));
    }
}
