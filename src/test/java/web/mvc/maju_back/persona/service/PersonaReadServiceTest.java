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
import web.mvc.maju_back.memory.repository.ApproxMemoryRepository;
import web.mvc.maju_back.memory.repository.ExactMemoryRepository;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;
import web.mvc.maju_back.persona.analysis.repository.KakaoAnalysisJobRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.dto.PersonaDetailResponse;
import web.mvc.maju_back.persona.dto.PersonaSummaryResponse;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;
import web.mvc.maju_back.persona.repository.PersonaRepository;
import web.mvc.maju_back.subscription.service.PersonaLimitService;

class PersonaReadServiceTest {

    private final PersonaRepository personaRepository = mock(PersonaRepository.class);

    private final PersonaService personaService = new PersonaServiceImpl(
            mock(MemberRepository.class), personaRepository, mock(PersonaCategoryRepository.class),
            mock(MemoryInfoRepository.class), mock(ExactMemoryRepository.class), mock(ApproxMemoryRepository.class),
            mock(PersonaLimitService.class), mock(KakaoAnalysisJobRepository.class));

    @Test
    void returnsSummariesInRepositoryOrder() {
        when(personaRepository.findByMemberIdAndStatusNotAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                1L, PersonaStatus.DRAFT))
                .thenReturn(List.of(persona("하루"), persona("레이")));

        List<PersonaSummaryResponse> result = personaService.getPersonas(1L);

        // DRAFT를 빼라는 조건으로 불러야 위에서 정한 결과가 돌아온다. 정렬은 DB가 하므로 순서를 바꾸지 않아야 한다
        assertEquals(List.of("하루", "레이"), result.stream().map(PersonaSummaryResponse::name).toList());
        assertEquals("연인", result.get(0).relationshipDescription());
        assertEquals(PersonaStatus.ACTIVE, result.get(0).status());
    }

    @Test
    void returnsEmptyListWhenMemberHasNoPersona() {
        when(personaRepository.findByMemberIdAndStatusNotAndDeletedAtIsNullOrderByUpdatedAtDescIdDesc(
                1L, PersonaStatus.DRAFT))
                .thenReturn(List.of());

        assertEquals(List.of(), personaService.getPersonas(1L));
    }

    @Test
    void returnsAllSettingsOfOwnPersona() {
        when(personaRepository.findByIdAndMemberIdAndStatusNotAndDeletedAtIsNull(10L, 1L, PersonaStatus.DRAFT))
                .thenReturn(Optional.of(persona("하루")));

        PersonaDetailResponse result = personaService.getPersona(1L, 10L);

        assertEquals("하루", result.name());
        assertEquals("자기", result.userCallName());
        assertEquals("반말,다정하게", result.speechStyle());
        assertEquals("기념일을 챙긴다", result.backgroundRules());
        assertEquals(PersonaStatus.ACTIVE, result.status());
    }

    @Test
    void throwsWhenPersonaIsMissingNotOwnedOrDraft() {
        // 없는 것, 남의 것, DRAFT 모두 조회 조건에 걸러져 결과가 비어 있다
        when(personaRepository.findByIdAndMemberIdAndStatusNotAndDeletedAtIsNull(10L, 1L, PersonaStatus.DRAFT))
                .thenReturn(Optional.empty());

        assertThrows(PersonaNotFoundException.class, () -> personaService.getPersona(1L, 10L));
    }

    private Persona persona(String name) {
        Persona persona = Persona.create(mock(Member.class),
                new PersonaInfo(name, "자기", "연인", "다정한", "반말,다정하게", "기념일을 챙긴다"));
        persona.activate();
        return persona;
    }
}
